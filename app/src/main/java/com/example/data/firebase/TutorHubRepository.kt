package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.Course
import com.example.data.model.CourseCoverKey
import com.example.data.model.CourseStatus
import com.example.data.model.Lesson
import com.example.data.model.LessonSessionType
import com.example.data.model.PaymentRecord
import com.example.data.model.PaymentStatus
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.util.UpiUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class TutorHubRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun handleFlowError(error: Throwable, uid: String, op: OperationType, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    // --- USER PROFILE ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user profile observation." }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    handleFlowError(error, uid, OperationType.GET, path)
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<UserProfile> {
        val path = "users/${user.uid}"
        return try {
            val uid = requireUserId()
            check(uid == user.uid) { "Signed-in user mismatch." }
            val docRef = db.collection("users").document(uid)
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val profile = existingSnap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (profile != null) return Result.success(profile)
            }
            val safeName = (user.displayName?.trim()?.takeIf { it.isNotEmpty() } ?: "Learner")
                .take(80)
            val safeEmail = (user.email?.trim()?.takeIf { it.length >= 3 } ?: "$uid@tutorhub.app")
                .take(120)
            val safePhoto = user.photoUrl?.toString()?.take(500)
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "displayName" to safeName,
                "email" to safeEmail,
                "photoUrl" to safePhoto,
                "role" to UserRole.STUDENT.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            val created = docRef.get().await()
                .toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: UserProfile(
                    id = uid,
                    userId = uid,
                    displayName = safeName,
                    email = safeEmail,
                    photoUrl = safePhoto,
                    role = UserRole.STUDENT.name
                )
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(
        userId: String,
        displayName: String,
        role: UserRole,
        upiId: String,
        bio: String
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user profile update." }
            val trimmedName = displayName.trim()
            require(trimmedName.length in 1..80) { "Name must be between 1 and 80 characters." }
            val trimmedUpi = upiId.trim()
            require(trimmedUpi.isEmpty() || UpiUtils.isValidUpiId(trimmedUpi)) {
                "Enter a valid UPI ID (for example: name@okicici)."
            }
            val trimmedBio = bio.trim()
            require(trimmedBio.length <= 300) { "Bio cannot exceed 300 characters." }

            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to trimmedName,
                    "role" to role.name,
                    "upiId" to trimmedUpi,
                    "bio" to trimmedBio,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- COURSES ---

    fun observePublishedCourses(): Flow<List<Course>> = flow {
        val uid = requireUserId()
        val path = "courses"
        emitAll(
            db.collection("courses")
                .whereEqualTo("status", CourseStatus.PUBLISHED.name)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Course::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    handleFlowError(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeTeacherCourses(teacherId: String): Flow<List<Course>> = flow {
        val uid = requireUserId()
        check(uid == teacherId) { "Refusing cross-teacher course stream." }
        val path = "courses"
        emitAll(
            db.collection("courses")
                .whereEqualTo("teacherId", teacherId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Course::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    handleFlowError(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeCourse(courseId: String): Flow<Course?> = flow {
        val uid = requireUserId()
        require(courseId.isNotBlank()) { "Course ID cannot be blank." }
        val path = "courses/$courseId"
        emitAll(
            db.collection("courses").document(courseId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(Course::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    handleFlowError(error, uid, OperationType.GET, path)
                    throw error
                }
        )
    }

    suspend fun createCourse(
        teacherName: String,
        teacherUpiId: String,
        title: String,
        subject: String,
        description: String,
        feeInr: Long,
        scheduleLabel: String,
        meetingUrl: String,
        coverKey: CourseCoverKey
    ): Result<String> {
        var docPath = "courses"
        return try {
            val uid = requireUserId()
            val trimmedTitle = title.trim()
            val trimmedSubject = subject.trim()
            val trimmedDesc = description.trim()
            val trimmedSchedule = scheduleLabel.trim()
            val trimmedUpi = teacherUpiId.trim()
            val trimmedMeeting = meetingUrl.trim()
            val trimmedTeacher = teacherName.trim().ifEmpty { "Educator" }.take(80)

            require(trimmedTitle.length in 3..100) { "Course title must be 3–100 characters." }
            require(trimmedSubject.length in 2..50) { "Subject must be 2–50 characters." }
            require(trimmedDesc.length in 10..800) { "Description must be 10–800 characters." }
            require(feeInr in 0L..500_000L) { "Fee must be between ₹0 and ₹5,00,000." }
            require(feeInr == 0L || UpiUtils.isValidUpiId(trimmedUpi)) {
                "Paid courses require a valid teacher UPI ID (e.g. mentor@okicici)."
            }
            require(trimmedSchedule.length in 3..80) { "Schedule must be 3–80 characters." }
            require(UpiUtils.isValidHttpsUrl(trimmedMeeting)) {
                "Live class link must start with https://"
            }

            val docRef = db.collection("courses").document()
            docPath = docRef.path

            val payload = mutableMapOf<String, Any?>(
                "teacherId" to uid,
                "teacherName" to trimmedTeacher,
                "teacherUpiId" to if (feeInr == 0L && trimmedUpi.isEmpty()) "" else trimmedUpi,
                "title" to trimmedTitle,
                "subject" to trimmedSubject,
                "description" to trimmedDesc,
                "feeInr" to feeInr,
                "scheduleLabel" to trimmedSchedule,
                "meetingUrl" to trimmedMeeting.ifEmpty { null },
                "coverKey" to coverKey.key,
                "status" to CourseStatus.PUBLISHED.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCourse(
        courseId: String,
        teacherName: String,
        teacherUpiId: String,
        title: String,
        subject: String,
        description: String,
        feeInr: Long,
        scheduleLabel: String,
        meetingUrl: String,
        coverKey: CourseCoverKey,
        status: CourseStatus
    ): Result<Unit> {
        val docPath = "courses/$courseId"
        return try {
            requireUserId()
            require(courseId.isNotBlank()) { "Course ID is required." }
            val trimmedTitle = title.trim()
            val trimmedSubject = subject.trim()
            val trimmedDesc = description.trim()
            val trimmedSchedule = scheduleLabel.trim()
            val trimmedUpi = teacherUpiId.trim()
            val trimmedMeeting = meetingUrl.trim()

            require(trimmedTitle.length in 3..100) { "Course title must be 3–100 characters." }
            require(trimmedSubject.length in 2..50) { "Subject must be 2–50 characters." }
            require(trimmedDesc.length in 10..800) { "Description must be 10–800 characters." }
            require(feeInr in 0L..500_000L) { "Fee must be between ₹0 and ₹5,00,000." }
            require(feeInr == 0L || UpiUtils.isValidUpiId(trimmedUpi)) {
                "Paid courses require a valid teacher UPI ID."
            }
            require(trimmedSchedule.length in 3..80) { "Schedule must be 3–80 characters." }
            require(UpiUtils.isValidHttpsUrl(trimmedMeeting)) {
                "Live class link must start with https://"
            }

            db.collection("courses").document(courseId).update(
                mapOf(
                    "teacherName" to teacherName.trim().ifEmpty { "Educator" }.take(80),
                    "teacherUpiId" to if (feeInr == 0L && trimmedUpi.isEmpty()) "" else trimmedUpi,
                    "title" to trimmedTitle,
                    "subject" to trimmedSubject,
                    "description" to trimmedDesc,
                    "feeInr" to feeInr,
                    "scheduleLabel" to trimmedSchedule,
                    "meetingUrl" to trimmedMeeting,
                    "coverKey" to coverKey.key,
                    "status" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- LESSONS ---

    fun observeLessons(courseId: String, teacherIdFilter: String? = null): Flow<List<Lesson>> = flow {
        val uid = requireUserId()
        require(courseId.isNotBlank()) { "Course ID cannot be blank." }
        val path = "courses/$courseId/lessons"
        val query = if (teacherIdFilter != null && teacherIdFilter == uid) {
            db.collection("courses").document(courseId).collection("lessons")
                .whereEqualTo("teacherId", uid)
        } else {
            db.collection("courses").document(courseId).collection("lessons")
                .whereEqualTo("published", true)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(Lesson::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.orderIndex }
                }
                .catch { error ->
                    handleFlowError(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun addLesson(
        courseId: String,
        title: String,
        summary: String,
        durationMinutes: Long,
        orderIndex: Long,
        sessionType: LessonSessionType,
        sessionLink: String
    ): Result<Unit> {
        var docPath = "courses/$courseId/lessons"
        return try {
            val uid = requireUserId()
            require(courseId.isNotBlank()) { "Course ID is required." }
            val trimmedTitle = title.trim()
            val trimmedSummary = summary.trim()
            val trimmedLink = sessionLink.trim()

            require(trimmedTitle.length in 2..100) { "Lesson title must be 2–100 characters." }
            require(trimmedSummary.length <= 500) { "Summary cannot exceed 500 characters." }
            require(durationMinutes in 1L..480L) { "Duration must be 1–480 minutes." }
            require(orderIndex in 1L..500L) { "Lesson number must be 1–500." }
            require(UpiUtils.isValidHttpsUrl(trimmedLink)) { "Session link must start with https://" }

            val docRef = db.collection("courses").document(courseId)
                .collection("lessons").document()
            docPath = docRef.path

            val payload = mutableMapOf<String, Any?>(
                "courseId" to courseId,
                "teacherId" to uid,
                "title" to trimmedTitle,
                "summary" to trimmedSummary,
                "durationMinutes" to durationMinutes,
                "orderIndex" to orderIndex,
                "sessionType" to sessionType.name,
                "sessionLink" to trimmedLink.ifEmpty { null },
                "published" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteLesson(courseId: String, lessonId: String): Result<Unit> {
        val docPath = "courses/$courseId/lessons/$lessonId"
        return try {
            requireUserId()
            require(courseId.isNotBlank() && lessonId.isNotBlank())
            db.collection("courses").document(courseId)
                .collection("lessons").document(lessonId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- UPI PAYMENTS & ENROLLMENTS ---

    fun observeStudentPayments(studentId: String): Flow<List<PaymentRecord>> = flow {
        val uid = requireUserId()
        check(uid == studentId) { "Refusing cross-student payment stream." }
        val path = "payments"
        emitAll(
            db.collection("payments")
                .whereEqualTo("studentId", studentId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PaymentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    handleFlowError(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeTeacherPayments(teacherId: String): Flow<List<PaymentRecord>> = flow {
        val uid = requireUserId()
        check(uid == teacherId) { "Refusing cross-teacher payment stream." }
        val path = "payments"
        emitAll(
            db.collection("payments")
                .whereEqualTo("teacherId", teacherId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PaymentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    handleFlowError(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun createPaymentIntent(course: Course, studentName: String): Result<PaymentRecord> {
        var docPath = "payments"
        return try {
            val uid = requireUserId()
            require(course.id.isNotBlank()) { "Course ID is missing." }
            val safeStudentName = studentName.trim().ifEmpty { "Student" }.take(80)
            val txnRef = "TH-${UUID.randomUUID().toString().replace("-", "").take(10).uppercase()}"
            val initialStatus = if (course.feeInr == 0L) PaymentStatus.VERIFIED.name else PaymentStatus.PENDING.name

            val docRef = db.collection("payments").document()
            docPath = docRef.path

            val payload = mapOf(
                "courseId" to course.id,
                "courseTitle" to course.title.take(100),
                "studentId" to uid,
                "studentName" to safeStudentName,
                "teacherId" to course.teacherId,
                "teacherName" to course.teacherName.take(80),
                "payeeUpiId" to course.teacherUpiId,
                "amountInr" to course.feeInr,
                "txnRef" to txnRef,
                "status" to initialStatus,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            val saved = docRef.get().await()
                .toObject(PaymentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: PaymentRecord(
                    id = docRef.id,
                    courseId = course.id,
                    courseTitle = course.title,
                    studentId = uid,
                    studentName = safeStudentName,
                    teacherId = course.teacherId,
                    teacherName = course.teacherName,
                    payeeUpiId = course.teacherUpiId,
                    amountInr = course.feeInr,
                    txnRef = txnRef,
                    status = initialStatus
                )
            Result.success(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun submitUpiPaymentUtr(
        paymentId: String,
        utrNumber: String,
        upiResponse: String? = null
    ): Result<Unit> {
        val docPath = "payments/$paymentId"
        return try {
            requireUserId()
            require(paymentId.isNotBlank()) { "Payment ID is missing." }
            val trimmedUtr = utrNumber.trim()
            require(trimmedUtr.length in 6..40) {
                "Enter a valid UPI UTR / Transaction ID (6–40 characters)."
            }
            val updates = mutableMapOf<String, Any?>(
                "status" to PaymentStatus.SUBMITTED.name,
                "utrNumber" to trimmedUtr,
                "upiResponse" to upiResponse?.trim()?.take(300)?.ifEmpty { null },
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            db.collection("payments").document(paymentId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun verifyOrRejectPayment(
        paymentId: String,
        approve: Boolean,
        teacherNote: String
    ): Result<Unit> {
        val docPath = "payments/$paymentId"
        return try {
            requireUserId()
            require(paymentId.isNotBlank()) { "Payment ID is missing." }
            val trimmedNote = teacherNote.trim().take(200)
            val nextStatus = if (approve) PaymentStatus.VERIFIED.name else PaymentStatus.REJECTED.name

            val updates = mutableMapOf<String, Any?>(
                "status" to nextStatus,
                "teacherNote" to trimmedNote.ifEmpty {
                    if (approve) "Confirmed via UPI ledger" else "Payment could not be verified"
                },
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            db.collection("payments").document(paymentId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun cancelPendingPayment(paymentId: String): Result<Unit> {
        val docPath = "payments/$paymentId"
        return try {
            requireUserId()
            require(paymentId.isNotBlank())
            db.collection("payments").document(paymentId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
