package com.example.expensetracking.core.automation

import com.example.expensetracking.core.domain.insights.RefundMatcher
import com.example.expensetracking.core.domain.repository.AccountRepository
import com.example.expensetracking.core.domain.repository.BillReminderRepository
import com.example.expensetracking.core.domain.repository.CategoryRepository
import com.example.expensetracking.core.domain.repository.DetectedTransactionRepository
import com.example.expensetracking.core.domain.repository.ScanResult
import com.example.expensetracking.core.domain.repository.TransactionRepository
import com.example.expensetracking.core.domain.repository.TransactionScanner
import com.example.expensetracking.core.domain.repository.UserPreferencesRepository
import com.example.expensetracking.core.domain.sms.BankSmsParser
import com.example.expensetracking.core.domain.sms.BillDueParser
import com.example.expensetracking.core.domain.sms.CategorySuggester
import com.example.expensetracking.core.domain.sms.ParsedSms
import com.example.expensetracking.core.domain.sms.TransferTarget
import com.example.expensetracking.core.domain.sms.UpiNotificationParser
import com.example.expensetracking.core.model.Account
import com.example.expensetracking.core.model.AccountType
import com.example.expensetracking.core.model.BillReminder
import com.example.expensetracking.core.model.BillStatus
import com.example.expensetracking.core.model.Category
import com.example.expensetracking.core.model.DetectedTransaction
import com.example.expensetracking.core.model.DetectionStatus
import com.example.expensetracking.core.model.PaymentChannel
import com.example.expensetracking.core.model.Transaction
import com.example.expensetracking.core.model.TransactionKind
import com.example.expensetracking.core.model.UserPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.MessageDigest
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns bank SMS and UPI-app notifications into [DetectedTransaction]s waiting for review,
 * and card statements into [BillReminder]s. Called by the 3-hourly worker, at app start,
 * from the review screen, by the SMS receiver and by the notification listener.
 */
@Singleton
class SmsImporter @Inject constructor(
    private val reader: SmsInboxReader,
    private val detectedRepository: DetectedTransactionRepository,
    private val billRepository: BillReminderRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val transactionRepository: TransactionRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val notifier: TransactionNotifier,
    private val clock: Clock,
) : TransactionScanner {

    /** Worker, receiver, listener and screen can all trigger an import; only one runs at a time. */
    private val mutex = Mutex()

    private data class Candidate(val message: RawSms, val parsed: ParsedSms, val sourceApp: String)

    override fun canScan(): Boolean = reader.hasPermission()

    override suspend fun scanNow(): ScanResult = mutex.withLock {
        val prefs = preferencesRepository.preferences.first()
        if (!prefs.smsDetectionEnabled) return ScanResult.Disabled
        if (!reader.hasPermission()) return ScanResult.PermissionMissing

        val now = clock.millis()
        val checkpoint = preferencesRepository.getSmsCheckpoint()
        val since = if (checkpoint <= 0) now - FIRST_SCAN_LOOKBACK_MILLIS else maxOf(checkpoint, now - MAX_LOOKBACK_MILLIS)
        val messages = reader.readSince(since)
        val added = importSmsLocked(messages, prefs)
        preferencesRepository.setSmsCheckpoint(maxOf(messages.maxOfOrNull { it.receivedAt } ?: since, checkpoint))
        ScanResult.Success(added.size)
    }

    /** Live path: messages straight from the SMS_RECEIVED broadcast. */
    suspend fun importIncoming(messages: List<RawSms>): Int = mutex.withLock {
        val prefs = preferencesRepository.preferences.first()
        if (!prefs.smsDetectionEnabled) return 0
        importSmsLocked(messages, prefs).size
    }

    /** A notification posted by a supported UPI app. */
    suspend fun importNotification(appName: String, title: String?, text: String?, postedAt: Long, packageName: String): Int =
        mutex.withLock {
            val prefs = preferencesRepository.preferences.first()
            if (!prefs.upiNotificationDetectionEnabled) return 0
            val parsed = UpiNotificationParser.parse(packageName, title, text) ?: return 0
            val body = listOfNotNull(title, text).joinToString(" · ")
            val message = RawSms(sender = appName, body = body, receivedAt = postedAt, sentAt = postedAt)
            store(listOf(Candidate(message, parsed, appName)), prefs).size
        }

    private suspend fun importSmsLocked(messages: List<RawSms>, prefs: UserPreferences): List<DetectedTransaction> {
        if (messages.isEmpty()) return emptyList()
        val candidates = mutableListOf<Candidate>()
        for (sms in messages) {
            val parsed = BankSmsParser.parse(sms.sender, sms.body)
            if (parsed != null) {
                candidates += Candidate(sms, parsed, SOURCE_SMS)
            } else {
                importBill(sms, prefs)
            }
        }
        return store(candidates, prefs)
    }

    private suspend fun importBill(sms: RawSms, prefs: UserPreferences) {
        val receivedOn = Instant.ofEpochMilli(sms.receivedAt).atZone(ZoneId.systemDefault()).toLocalDate()
        val bill = BillDueParser.parse(sms.sender, sms.body, receivedOn) ?: return
        if (bill.dueDate.isBefore(LocalDate.now(clock))) return
        val reminder = BillReminder(
            id = fingerprint(sms),
            bankName = bill.bankName,
            cardHint = bill.cardHint,
            totalDue = bill.totalDue,
            minimumDue = bill.minimumDue,
            dueDate = bill.dueDate,
            sender = sms.sender,
            messageBody = sms.body,
            receivedAt = Instant.ofEpochMilli(sms.receivedAt),
            status = BillStatus.PENDING,
        )
        if (billRepository.addIfNew(reminder) && prefs.billRemindersEnabled) {
            notifier.notifyBillStatement(reminder)
        }
    }

    private suspend fun store(candidates: List<Candidate>, prefs: UserPreferences): List<DetectedTransaction> {
        if (candidates.isEmpty()) return emptyList()
        val accounts = accountRepository.observeAccounts().first()
        val categories = categoryRepository.observeCategories().first()
        val today = LocalDate.now(clock)
        // Loaded only if one of the messages is a refund.
        var expensesCache: List<Transaction>? = null
        suspend fun expenses(): List<Transaction> = expensesCache ?: transactionRepository
            .observeTransactions(today.minusDays(REFUND_LOOKBACK_DAYS), today)
            .first()
            .also { expensesCache = it }

        val detections = candidates.map { c ->
            val refundOf = if (c.parsed.isRefund) {
                RefundMatcher.bestMatch(expenses(), c.parsed.merchant, c.parsed.amount, today)
            } else {
                null
            }
            toDetection(c, accounts, categories, refundOf)
        }
        val added = detectedRepository.addNew(detections)
        if (added.isNotEmpty() && prefs.detectionNotificationsEnabled) {
            notifier.notifyDetected(added, detectedRepository.observePendingCount().first())
        }
        return added
    }

    private suspend fun toDetection(
        candidate: Candidate,
        accounts: List<Account>,
        categories: List<Category>,
        refundOf: Transaction?,
    ): DetectedTransaction {
        val (sms, parsed) = candidate
        val receivedAt = Instant.ofEpochMilli(sms.receivedAt)
        val (fromId, toId) = when (parsed.kind) {
            TransactionKind.TRANSFER -> matchTransfer(parsed, sms.body, accounts)
            else -> matchAccount(parsed, sms.body, accounts) to null
        }
        val categoryId = when {
            parsed.kind == TransactionKind.TRANSFER -> null
            // A refund counts against the category of the expense it refunds.
            refundOf != null -> refundOf.category.id
            else -> {
                val valid = categories.filter { it.kind == parsed.kind }.map { it.id }.toSet()
                val learned = parsed.merchant?.let { detectedRepository.learnedCategoryFor(it) }
                val guessed = CategorySuggester.suggest(parsed.kind, parsed.merchant, sms.body, parsed.channel)
                listOfNotNull(learned, guessed).firstOrNull { it in valid }
            }
        }
        val detection = DetectedTransaction(
            id = fingerprint(sms),
            amount = parsed.amount,
            kind = parsed.kind,
            merchant = parsed.merchant,
            bankName = parsed.bankName,
            accountHint = parsed.accountHint,
            channel = parsed.channel,
            referenceNumber = parsed.referenceNumber,
            availableBalance = parsed.availableBalance,
            sender = sms.sender,
            messageBody = sms.body,
            receivedAt = receivedAt,
            sourceApp = candidate.sourceApp,
            suggestedAccountId = fromId ?: refundOf?.account?.id,
            suggestedCategoryId = categoryId,
            suggestedToAccountId = toId,
            suggestedRefundOfId = refundOf?.id,
            possibleDuplicate = false,
            status = DetectionStatus.PENDING,
        )
        return detection.copy(possibleDuplicate = detectedRepository.hasSimilarTransaction(detection, receivedAt))
    }

    /** Same message -> same id, whether it came from the inbox scan or the live broadcast. */
    private fun fingerprint(sms: RawSms): String {
        val time = if (sms.sentAt > 0) sms.sentAt else sms.receivedAt
        val digest = MessageDigest.getInstance("SHA-256").digest("${sms.sender}|$time|${sms.body}".toByteArray())
        return "sms_" + digest.take(16).joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val SOURCE_SMS = "SMS"

        /** The first scan after opting in looks back a week, so recent payments can be reviewed. */
        const val FIRST_SCAN_LOOKBACK_MILLIS = 7L * 24 * 60 * 60 * 1000
        private const val MAX_LOOKBACK_MILLIS = 30L * 24 * 60 * 60 * 1000
        private const val REFUND_LOOKBACK_DAYS = 90L

        /** Last digits first, then a credit card for card spends, then the bank's name. */
        internal fun matchAccount(parsed: ParsedSms, body: String, accounts: List<Account>): String? {
            parsed.accountHint?.let { hint ->
                accounts.firstOrNull { account -> digitsMatch(account, hint) }?.let { return it.id }
            }
            val isCreditCard = body.contains("credit card", ignoreCase = true) ||
                (parsed.channel == PaymentChannel.CARD && parsed.bankName?.endsWith("Card") == true)
            if (isCreditCard) {
                accounts.singleOrNull { it.type == AccountType.CREDIT_CARD }?.let { return it.id }
            }
            val bank = parsed.bankName?.takeUnless { isCreditCard } ?: return null
            return accounts
                .filter { it.type == AccountType.BANK }
                .singleOrNull { it.name.contains(bank, ignoreCase = true) || bank.contains(it.name, ignoreCase = true) }
                ?.id
        }

        /** (from, to) for ATM cash and card-bill payments. */
        internal fun matchTransfer(parsed: ParsedSms, body: String, accounts: List<Account>): Pair<String?, String?> {
            val cards = accounts.filter { it.type == AccountType.CREDIT_CARD }
            return when (parsed.transferTarget) {
                TransferTarget.CASH ->
                    matchAccount(parsed, body, accounts) to accounts.firstOrNull { it.type == AccountType.CASH }?.id
                TransferTarget.CREDIT_CARD -> {
                    val card = parsed.accountHint?.takeIf { parsed.hintIsDestination }
                        ?.let { hint -> cards.firstOrNull { digitsMatch(it, hint) } }
                        ?: cards.singleOrNull()
                    val from = if (parsed.hintIsDestination) null else matchAccount(parsed.copy(channel = PaymentChannel.OTHER), "", accounts)
                    from to card?.id
                }
                null -> matchAccount(parsed, body, accounts) to null
            }
        }

        private fun digitsMatch(account: Account, hint: String): Boolean {
            val digits = account.lastFourDigits?.takeIf { it.length >= 3 } ?: return false
            return digits.endsWith(hint) || hint.endsWith(digits)
        }
    }
}
