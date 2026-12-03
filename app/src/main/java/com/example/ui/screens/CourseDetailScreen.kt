package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.Course
import com.example.data.model.CourseStatus
import com.example.data.model.Lesson
import com.example.data.model.LessonSessionType
import com.example.data.model.PaymentRecord
import com.example.data.model.PaymentStatus
import com.example.data.model.UiState
import com.example.ui.components.CourseCoverBanner
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PaymentStatusChip
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SageContainer
import com.example.ui.theme.SageEmerald
import com.example.util.UpiUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseDetailScreen(
    currentUserId: String,
    courseState: UiState<Course?>,
    lessonsState: UiState<List<Lesson>>,
    studentPayment: PaymentRecord?,
    isBusy: Boolean,
    onBack: () -> Unit,
    onInitiatePayment: (Course) -> Unit,
    onOpenCheckout: (PaymentRecord) -> Unit,
    onAddLesson: (title: String, summary: String, duration: Long, order: Long, type: LessonSessionType, link: String) -> Unit,
    onDeleteLesson: (String) -> Unit,
    onToggleCourseStatus: (Course, CourseStatus) -> Unit,
    onInfoMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var showAddLessonDialog by remember { mutableStateOf(false) }

    val course = (courseState as? UiState.Success)?.data
    val isTeacherOwner = course != null && course.teacherId == currentUserId
    val isEnrolled = isTeacherOwner || studentPayment?.paymentStatus == PaymentStatus.VERIFIED

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(course?.subject ?: "Course Detail") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        bottomBar = {
            if (course != null && !isTeacherOwner) {
                Surface(
                    tonalElevation = 6.dp,
                    shadowElevation = 8.dp,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Course Fee",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = UpiUtils.formatInr(course.feeInr),
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        when (studentPayment?.paymentStatus) {
                            PaymentStatus.VERIFIED -> {
                                Button(
                                    onClick = {
                                        val url = course.meetingUrl
                                        if (!url.isNullOrBlank()) {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                            }.onFailure {
                                                onInfoMessage("Could not open link: $url")
                                            }
                                        } else {
                                            onInfoMessage("You are enrolled! Check lessons below.")
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = SageEmerald),
                                    modifier = Modifier.height(50.dp).testTag("join_live_class_button")
                                ) {
                                    Icon(Icons.Filled.VideoCall, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(if (!course.meetingUrl.isNullOrBlank()) "Join Live Class" else "Enrolled")
                                }
                            }
                            PaymentStatus.PENDING -> {
                                Button(
                                    onClick = { onOpenCheckout(studentPayment) },
                                    modifier = Modifier.height(50.dp).testTag("resume_upi_button")
                                ) {
                                    Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Complete UPI Pay")
                                }
                            }
                            PaymentStatus.SUBMITTED -> {
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "UTR Verifying...",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                    )
                                }
                            }
                            else -> {
                                Button(
                                    onClick = { onInitiatePayment(course) },
                                    enabled = !isBusy,
                                    modifier = Modifier.height(50.dp).testTag("enroll_pay_upi_button")
                                ) {
                                    Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        if (course.feeInr == 0L) "Enroll Free"
                                        else "Pay ${UpiUtils.formatInr(course.feeInr)} via UPI"
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when (courseState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Box(modifier = Modifier.padding(20.dp)) {
                        EmptyStateCard(
                            icon = Icons.Filled.Description,
                            title = "Could not load course",
                            subtitle = courseState.message
                        )
                    }
                }
                is UiState.Success -> {
                    if (course == null) {
                        Box(modifier = Modifier.padding(20.dp)) {
                            EmptyStateCard(
                                icon = Icons.Filled.Description,
                                title = "Course unavailable",
                                subtitle = "This course may have been removed or archived."
                            )
                        }
                    } else {
                        val lessons = (lessonsState as? UiState.Success)?.data.orEmpty()
                        LazyColumn(
                            modifier = Modifier.widthIn(max = 680.dp).fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(190.dp)
                                        .clip(MaterialTheme.shapes.extraLarge)
                                ) {
                                    CourseCoverBanner(
                                        coverKey = course.cover,
                                        contentDescription = "${course.title} cover",
                                        modifier = Modifier.matchParentSize()
                                    )
                                    if (studentPayment != null) {
                                        PaymentStatusChip(
                                            status = studentPayment.paymentStatus,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(14.dp)
                                        )
                                    }
                                    Column(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(16.dp)
                                    ) {
                                        Text(
                                            text = course.title,
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = androidx.compose.ui.graphics.Color.White
                                        )
                                        Text(
                                            text = "By ${course.teacherName}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.9f)
                                        )
                                    }
                                }
                            }

                            item {
                                Card(
                                    shape = MaterialTheme.shapes.large,
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Schedule,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = course.scheduleLabel,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Text(
                                            text = course.description,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (course.teacherUpiId.isNotBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant
                                            ) {
                                                Text(
                                                    text = "Teacher UPI ID: ${course.teacherUpiId}",
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontFamily = JetBrainsMonoFontFamily
                                                    ),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                                )
                                            }
                                        }
                                        if (isTeacherOwner) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Button(
                                                    onClick = { showAddLessonDialog = true },
                                                    modifier = Modifier.weight(1f).testTag("add_lesson_button")
                                                ) {
                                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("Add Lesson")
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        val next = if (course.courseStatus == CourseStatus.PUBLISHED) {
                                                            CourseStatus.ARCHIVED
                                                        } else {
                                                            CourseStatus.PUBLISHED
                                                        }
                                                        onToggleCourseStatus(course, next)
                                                    },
                                                    enabled = !isBusy
                                                ) {
                                                    Text(
                                                        if (course.courseStatus == CourseStatus.PUBLISHED) "Archive" else "Publish"
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Curriculum (${lessons.size})",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    if (!isEnrolled) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Lock,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Enroll to unlock links",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            if (lessons.isEmpty()) {
                                item {
                                    EmptyStateCard(
                                        icon = Icons.Filled.PlayCircle,
                                        title = "No lessons added yet",
                                        subtitle = if (isTeacherOwner) {
                                            "Tap Add Lesson above to publish live sessions, recorded videos, or study notes."
                                        } else {
                                            "The instructor will publish curriculum sessions here soon."
                                        }
                                    )
                                }
                            } else {
                                items(lessons, key = { it.id }) { lesson ->
                                    LessonRowCard(
                                        lesson = lesson,
                                        isEnrolled = isEnrolled,
                                        isTeacherOwner = isTeacherOwner,
                                        onOpenLink = { url ->
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                            }.onFailure {
                                                onInfoMessage("Could not open session link")
                                            }
                                        },
                                        onDelete = { onDeleteLesson(lesson.id) }
                                    )
                                }
                            }
                            item { Spacer(modifier = Modifier.height(32.dp)) }
                        }
                    }
                }
            }
        }
    }

    if (showAddLessonDialog) {
        val nextOrder = ((lessonsState as? UiState.Success)?.data?.size ?: 0) + 1L
        AddLessonDialog(
            defaultOrder = nextOrder,
            isBusy = isBusy,
            onDismiss = { showAddLessonDialog = false },
            onSave = { title, summary, duration, order, type, link ->
                onAddLesson(title, summary, duration, order, type, link)
                showAddLessonDialog = false
            }
        )
    }
}

@Composable
private fun LessonRowCard(
    lesson: Lesson,
    isEnrolled: Boolean,
    isTeacherOwner: Boolean,
    onOpenLink: (String) -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "#${lesson.orderIndex}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Column {
                        Text(
                            text = lesson.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${lesson.type.label} • ${lesson.durationMinutes} min",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (isTeacherOwner) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete lesson",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            if (lesson.summary.isNotBlank()) {
                Text(
                    text = lesson.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val link = lesson.sessionLink
            if (!link.isNullOrBlank()) {
                if (isEnrolled) {
                    OutlinedButton(
                        onClick = { onOpenLink(link) },
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayCircle,
                            contentDescription = null,
                            tint = SageEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open ${lesson.type.label}", color = SageEmerald)
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SageContainer.copy(alpha = 0.5f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(14.dp))
                            Text(
                                text = "Complete UPI payment to access session link",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddLessonDialog(
    defaultOrder: Long,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (title: String, summary: String, duration: Long, order: Long, type: LessonSessionType, link: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf("") }
    var durationText by remember { mutableStateOf("60") }
    var orderText by remember { mutableStateOf(defaultOrder.toString()) }
    var sessionType by remember { mutableStateOf(LessonSessionType.LIVE) }
    var sessionLink by remember { mutableStateOf("") }

    val duration = durationText.toLongOrNull() ?: 0L
    val order = orderText.toLongOrNull() ?: 0L
    val validLink = UpiUtils.isValidHttpsUrl(sessionLink)
    val canSave = title.trim().length >= 2 && duration in 1..480 && order in 1..500 && validLink && !isBusy

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Lesson") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(100) },
                    label = { Text("Lesson Title *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("lesson_title_input")
                )
                OutlinedTextField(
                    value = summary,
                    onValueChange = { summary = it.take(500) },
                    label = { Text("Topics / Notes") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = orderText,
                        onValueChange = { orderText = it.filter(Char::isDigit).take(3) },
                        label = { Text("Lesson #") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = durationText,
                        onValueChange = { durationText = it.filter(Char::isDigit).take(3) },
                        label = { Text("Mins") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LessonSessionType.entries.forEach { type ->
                        FilterChip(
                            selected = sessionType == type,
                            onClick = { sessionType = type },
                            label = { Text(type.name) }
                        )
                    }
                }
                OutlinedTextField(
                    value = sessionLink,
                    onValueChange = { sessionLink = it.take(300) },
                    label = { Text("Session Link (optional https://)") },
                    placeholder = { Text("https://meet.google.com/...") },
                    isError = !validLink,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, summary, duration, order, sessionType, sessionLink) },
                enabled = canSave,
                modifier = Modifier.testTag("save_lesson_button")
            ) {
                Text("Add Lesson")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
