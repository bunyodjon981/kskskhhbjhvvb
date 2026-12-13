package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ServiceType(
    val code: String,
    val title: String,
    val subtitle: String,
    val description: String,
    val unitLabel: String,
) {
    VIDEO_LIKE(
        code = "VIDEO_LIKE",
        title = "Video uchun Like + Prosmotr",
        subtitle = "Jonli O'zbek foydalanuvchilardan layk va ko'rish",
        description = "Videongizga har 5 soniyada haqiqiy O'zbek foydalanuvchilar tomonidan jonli like bosiladi va har bir like bilan birga 1:1 nisbatda video prosmotr (ko'rish) ham qo'shiladi. Hech qanday bot ishlatilmaydi va akkauntga ban xavfi yo'q.",
        unitLabel = "like",
    ),
    FOLLOWERS(
        code = "FOLLOWERS",
        title = "Obuna yig'ish",
        subtitle = "Haqiqiy O'zbek obunachilar — xavfsiz o'sish",
        description = "Profilingizga haqiqiy jonli O'zbek hisoblardan ketma-ket har 5 soniyada obuna qo'shiladi. Agar biror hisob sizga allaqachon obuna bo'lgan bo'lsa, u o'tkazib yuboriladi va boshqa hisobdan obuna qilinadi. Ban xavfi yo'q.",
        unitLabel = "obuna",
    ),
    COMMENT(
        code = "COMMENT",
        title = "Kommentga izoh",
        subtitle = "Avto emoji yoki o'zingiz yozgan izohlar",
        description = "Videongiz ostiga jonli O'zbek hisoblardan ketma-ket izoh (komment) yoziladi. Avto rejimda 3 tadan 8 tagacha chiroyli emojilar yuboriladi, Qo'lda rejimda esa har bir izoh matnini o'zingiz yozishingiz mumkin.",
        unitLabel = "izoh",
    );

    companion object {
        fun fromCode(code: String): ServiceType =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: VIDEO_LIKE
    }
}

enum class CommentMode(val code: String, val title: String) {
    AUTO("AUTO", "Avto"),
    MANUAL("MANUAL", "Qo'lda"),
}

enum class OrderStatus(val code: String, val title: String) {
    RUNNING("RUNNING", "Bajarilmoqda"),
    COMPLETED("COMPLETED", "Bajarildi"),
    CANCELLED("CANCELLED", "Bekor qilindi"),
    REFUNDED("REFUNDED", "Pul qaytarildi");

    companion object {
        fun fromCode(code: String): OrderStatus =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: RUNNING
    }
}

@Keep
@IgnoreExtraProperties
data class UserWalletProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val activeIgUserId: String = "",
    val activeIgUsername: String = "",
    val activeIgProfilePic: String = "",
    val balanceSom: Long = 0L,
    val lastRefundOrderId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val message: String = "",
    val amountDelta: Long = 0L,
    val newBalance: Long = 0L,
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ServicePackage(
    @DocumentId val id: String = "",
    val serviceType: String = ServiceType.VIDEO_LIKE.code,
    val title: String = "",
    val quantity: Int = 5,
    val priceSom: Long = 1000L,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ServiceOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val serviceType: String = ServiceType.VIDEO_LIKE.code,
    val packageId: String = "",
    val packageTitle: String = "",
    val quantity: Int = 0,
    val completedCount: Int = 0,
    val totalPriceSom: Long = 0L,
    val refundedSom: Long = 0L,
    val targetInput: String = "",
    val targetId: String = "",
    val targetTitle: String = "",
    val targetPreviewUrl: String = "",
    val commentMode: String = "",
    val status: String = OrderStatus.RUNNING.code,
    val actorAccountIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PoolIgAccount(
    @DocumentId val id: String = "",
    val igUserId: String = "",
    val username: String = "",
    val fullName: String = "",
    val profilePicUrl: String = "",
    val sessionId: String = "",
    val csrfToken: String = "",
    val cookiesRaw: String = "",
    val addedByUid: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toIgSession(): IgSession = IgSession(
        userId = igUserId,
        username = username,
        sessionId = sessionId,
        csrfToken = csrfToken,
        cookiesRaw = cookiesRaw,
    )
}

@Keep
@IgnoreExtraProperties
data class CatalogMeta(
    @DocumentId val id: String = "",
    val seeded: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

fun defaultSeedPackages(): List<ServicePackage> = listOf(
    ServicePackage(
        id = "pkg_like_5",
        serviceType = ServiceType.VIDEO_LIKE.code,
        title = "5 ta like",
        quantity = 5,
        priceSom = 1000L,
        active = true,
    ),
    ServicePackage(
        id = "pkg_like_10",
        serviceType = ServiceType.VIDEO_LIKE.code,
        title = "10 ta like",
        quantity = 10,
        priceSom = 2000L,
        active = true,
    ),
    ServicePackage(
        id = "pkg_follow_5",
        serviceType = ServiceType.FOLLOWERS.code,
        title = "5 ta obuna",
        quantity = 5,
        priceSom = 2000L,
        active = true,
    ),
    ServicePackage(
        id = "pkg_follow_10",
        serviceType = ServiceType.FOLLOWERS.code,
        title = "10 ta obuna",
        quantity = 10,
        priceSom = 4000L,
        active = true,
    ),
    ServicePackage(
        id = "pkg_comment_5",
        serviceType = ServiceType.COMMENT.code,
        title = "5 ta izoh",
        quantity = 5,
        priceSom = 1000L,
        active = true,
    ),
    ServicePackage(
        id = "pkg_comment_10",
        serviceType = ServiceType.COMMENT.code,
        title = "10 ta izoh",
        quantity = 10,
        priceSom = 2000L,
        active = true,
    ),
)

fun formatSom(amount: Long): String {
    val absStr = kotlin.math.abs(amount).toString()
    val sb = StringBuilder()
    var count = 0
    for (i in absStr.length - 1 downTo 0) {
        sb.append(absStr[i])
        count++
        if (count % 3 == 0 && i > 0) sb.append(' ')
    }
    val formatted = sb.reverse().toString()
    return if (amount < 0) "-$formatted so'm" else "$formatted so'm"
}
