package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole {
    STUDENT,
    TEACHER;

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: STUDENT
    }
}

enum class CourseStatus {
    PUBLISHED,
    ARCHIVED;

    companion object {
        fun fromRaw(raw: String?): CourseStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PUBLISHED
    }
}

enum class CourseCoverKey(val key: String, val label: String) {
    MATH("math", "Math & Science"),
    CODING("coding", "Coding & Tech"),
    GENERAL("general", "Design & Humanities");

    companion object {
        fun fromRaw(raw: String?): CourseCoverKey =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: GENERAL
    }
}

enum class LessonSessionType(val label: String) {
    LIVE("Live Class"),
    RECORDED("Recorded Video"),
    NOTES("Study Notes");

    companion object {
        fun fromRaw(raw: String?): LessonSessionType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LIVE
    }
}

enum class PaymentStatus(val label: String) {
    PENDING("Pending UPI"),
    SUBMITTED("UTR Submitted"),
    VERIFIED("Enrolled & Verified"),
    REJECTED("Declined");

    companion object {
        fun fromRaw(raw: String?): PaymentStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String? = null,
    val role: String = UserRole.STUDENT.name,
    val upiId: String? = null,
    val bio: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val userRole: UserRole get() = UserRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class Course(
    @DocumentId val id: String = "",
    val teacherId: String = "",
    val teacherName: String = "",
    val teacherUpiId: String = "",
    val title: String = "",
    val subject: String = "",
    val description: String = "",
    val feeInr: Long = 0L,
    val scheduleLabel: String = "",
    val meetingUrl: String? = null,
    val coverKey: String = CourseCoverKey.GENERAL.key,
    val status: String = CourseStatus.PUBLISHED.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val cover: CourseCoverKey get() = CourseCoverKey.fromRaw(coverKey)
    val courseStatus: CourseStatus get() = CourseStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class Lesson(
    @DocumentId val id: String = "",
    val courseId: String = "",
    val teacherId: String = "",
    val title: String = "",
    val summary: String = "",
    val durationMinutes: Long = 45L,
    val orderIndex: Long = 1L,
    val sessionType: String = LessonSessionType.LIVE.name,
    val sessionLink: String? = null,
    val published: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val type: LessonSessionType get() = LessonSessionType.fromRaw(sessionType)
}

@Keep
@IgnoreExtraProperties
data class PaymentRecord(
    @DocumentId val id: String = "",
    val courseId: String = "",
    val courseTitle: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val teacherId: String = "",
    val teacherName: String = "",
    val payeeUpiId: String = "",
    val amountInr: Long = 0L,
    val txnRef: String = "",
    val status: String = PaymentStatus.PENDING.name,
    val utrNumber: String? = null,
    val upiResponse: String? = null,
    val teacherNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val paymentStatus: PaymentStatus get() = PaymentStatus.fromRaw(status)
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
