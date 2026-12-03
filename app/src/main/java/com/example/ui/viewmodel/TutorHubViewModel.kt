package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.TutorHubRepository
import com.example.data.model.Course
import com.example.data.model.CourseCoverKey
import com.example.data.model.CourseStatus
import com.example.data.model.Lesson
import com.example.data.model.LessonSessionType
import com.example.data.model.PaymentRecord
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TutorHubViewModel(
    private val repository: TutorHubRepository,
    val currentUserId: String
) : ViewModel() {

    private fun <T> Flow<T>.toUiStateFlow(
        label: String
    ): StateFlow<UiState<T>> = this
        .map<T, UiState<T>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing $label", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $label"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val userProfile: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId).toUiStateFlow("profile")

    val publishedCourses: StateFlow<UiState<List<Course>>> =
        repository.observePublishedCourses().toUiStateFlow("courses")

    val teacherCourses: StateFlow<UiState<List<Course>>> =
        repository.observeTeacherCourses(currentUserId).toUiStateFlow("teaching courses")

    val studentPayments: StateFlow<UiState<List<PaymentRecord>>> =
        repository.observeStudentPayments(currentUserId).toUiStateFlow("student payments")

    val teacherPayments: StateFlow<UiState<List<PaymentRecord>>> =
        repository.observeTeacherPayments(currentUserId).toUiStateFlow("teacher payments")

    private val _selectedCourseId = MutableStateFlow<String?>(null)
    val selectedCourseId: StateFlow<String?> = _selectedCourseId.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedCourse: StateFlow<UiState<Course?>> = _selectedCourseId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(null) else repository.observeCourse(id)
        }
        .toUiStateFlow("course detail")

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedCourseLessons: StateFlow<UiState<List<Lesson>>> = _selectedCourseId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(emptyList()) else repository.observeLessons(id)
        }
        .toUiStateFlow("lessons")

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _activeCheckoutPaymentId = MutableStateFlow<String?>(null)
    val activeCheckoutPaymentId: StateFlow<String?> = _activeCheckoutPaymentId.asStateFlow()

    init {
        viewModelScope.launch {
            Firebase.auth.currentUser?.let { user ->
                repository.ensureUserProfile(user)
            }
        }
    }

    fun selectCourse(courseId: String?) {
        _selectedCourseId.value = courseId
    }

    fun setActiveCheckoutPayment(paymentId: String?) {
        _activeCheckoutPaymentId.value = paymentId
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun showMessage(msg: String) {
        _actionMessage.value = msg
    }

    fun switchRole(newRole: UserRole) {
        val current = (userProfile.value as? UiState.Success)?.data ?: return
        if (current.userRole == newRole) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateUserProfile(
                userId = currentUserId,
                displayName = current.displayName,
                role = newRole,
                upiId = current.upiId.orEmpty(),
                bio = current.bio.orEmpty()
            )
            _isBusy.value = false
            result.onSuccess {
                _actionMessage.value = if (newRole == UserRole.TEACHER) {
                    "Switched to Teacher Studio"
                } else {
                    "Switched to Student Learning Mode"
                }
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Could not switch role"
            }
        }
    }

    fun saveProfile(displayName: String, role: UserRole, upiId: String, bio: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateUserProfile(currentUserId, displayName, role, upiId, bio)
            _isBusy.value = false
            result.onSuccess {
                _actionMessage.value = "Profile saved"
                onDone()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to save profile"
            }
        }
    }

    fun createCourse(
        teacherName: String,
        teacherUpiId: String,
        title: String,
        subject: String,
        description: String,
        feeInr: Long,
        scheduleLabel: String,
        meetingUrl: String,
        coverKey: CourseCoverKey,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.createCourse(
                teacherName = teacherName,
                teacherUpiId = teacherUpiId,
                title = title,
                subject = subject,
                description = description,
                feeInr = feeInr,
                scheduleLabel = scheduleLabel,
                meetingUrl = meetingUrl,
                coverKey = coverKey
            )
            _isBusy.value = false
            result.onSuccess { id ->
                _actionMessage.value = "Course published!"
                onCreated(id)
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to publish course"
            }
        }
    }

    fun updateCourseStatus(course: Course, status: CourseStatus) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateCourse(
                courseId = course.id,
                teacherName = course.teacherName,
                teacherUpiId = course.teacherUpiId,
                title = course.title,
                subject = course.subject,
                description = course.description,
                feeInr = course.feeInr,
                scheduleLabel = course.scheduleLabel,
                meetingUrl = course.meetingUrl.orEmpty(),
                coverKey = course.cover,
                status = status
            )
            _isBusy.value = false
            result.onSuccess {
                _actionMessage.value = if (status == CourseStatus.PUBLISHED) "Course published" else "Course archived"
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to update course"
            }
        }
    }

    fun addLesson(
        courseId: String,
        title: String,
        summary: String,
        durationMinutes: Long,
        orderIndex: Long,
        sessionType: LessonSessionType,
        sessionLink: String,
        onAdded: () -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addLesson(
                courseId = courseId,
                title = title,
                summary = summary,
                durationMinutes = durationMinutes,
                orderIndex = orderIndex,
                sessionType = sessionType,
                sessionLink = sessionLink
            )
            _isBusy.value = false
            result.onSuccess {
                _actionMessage.value = "Lesson added to curriculum"
                onAdded()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to add lesson"
            }
        }
    }

    fun deleteLesson(courseId: String, lessonId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteLesson(courseId, lessonId)
            _isBusy.value = false
            result.onSuccess {
                _actionMessage.value = "Lesson removed"
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to remove lesson"
            }
        }
    }

    fun initiateEnrollmentOrPayment(course: Course, studentName: String, onPaymentReady: (PaymentRecord) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.createPaymentIntent(course, studentName)
            _isBusy.value = false
            result.onSuccess { record ->
                if (record.amountInr == 0L) {
                    _actionMessage.value = "Enrolled in ${course.title}!"
                } else {
                    _activeCheckoutPaymentId.value = record.id
                    onPaymentReady(record)
                }
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Could not start UPI checkout"
            }
        }
    }

    fun submitUpiUtr(paymentId: String, utrNumber: String, upiResponse: String? = null, onSubmitted: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.submitUpiPaymentUtr(paymentId, utrNumber, upiResponse)
            _isBusy.value = false
            result.onSuccess {
                _actionMessage.value = "UPI reference submitted for verification!"
                onSubmitted()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Invalid UTR or update error"
            }
        }
    }

    fun verifyOrRejectPayment(paymentId: String, approve: Boolean, teacherNote: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.verifyOrRejectPayment(paymentId, approve, teacherNote)
            _isBusy.value = false
            result.onSuccess {
                _actionMessage.value = if (approve) {
                    "Payment verified — student enrolled!"
                } else {
                    "Payment marked declined"
                }
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to update payment status"
            }
        }
    }

    fun cancelPendingPayment(paymentId: String, onCancelled: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.cancelPendingPayment(paymentId)
            _isBusy.value = false
            result.onSuccess {
                if (_activeCheckoutPaymentId.value == paymentId) {
                    _activeCheckoutPaymentId.value = null
                }
                _actionMessage.value = "Pending payment cancelled"
                onCancelled()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Could not cancel payment"
            }
        }
    }

    private companion object {
        const val TAG = "TutorHubVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
