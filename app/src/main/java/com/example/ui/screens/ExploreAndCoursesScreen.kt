package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CastForEducation
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Course
import com.example.data.model.CourseCoverKey
import com.example.data.model.PaymentRecord
import com.example.data.model.PaymentStatus
import com.example.data.model.UiState
import com.example.ui.components.CourseCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.SageContainer
import com.example.ui.theme.SageEmerald
import com.example.util.UpiUtils

@Composable
fun StudentDiscoverScreen(
    coursesState: UiState<List<Course>>,
    paymentsState: UiState<List<PaymentRecord>>,
    onCourseClick: (String) -> Unit,
    onSwitchToTeacher: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCoverFilter by remember { mutableStateOf<CourseCoverKey?>(null) }

    val paymentsByCourse = remember(paymentsState) {
        val list = (paymentsState as? UiState.Success)?.data.orEmpty()
        list.associateBy { it.courseId }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        when (coursesState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Box(modifier = Modifier.padding(20.dp)) {
                    EmptyStateCard(
                        icon = Icons.Filled.AutoStories,
                        title = "Could not load courses",
                        subtitle = coursesState.message
                    )
                }
            }
            is UiState.Success -> {
                val filtered = remember(coursesState.data, searchQuery, selectedCoverFilter) {
                    coursesState.data.filter { course ->
                        val matchesFilter = selectedCoverFilter == null || course.cover == selectedCoverFilter
                        val q = searchQuery.trim()
                        val matchesQuery = q.isEmpty() ||
                            course.title.contains(q, ignoreCase = true) ||
                            course.subject.contains(q, ignoreCase = true) ||
                            course.teacherName.contains(q, ignoreCase = true)
                        matchesFilter && matchesQuery
                    }
                }

                LazyColumn(
                    modifier = Modifier.widthIn(max = 680.dp).fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "Explore Live Batches",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search subjects, courses, or teachers") },
                                leadingIcon = {
                                    Icon(Icons.Filled.Search, contentDescription = null)
                                },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("discover_search_input")
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = selectedCoverFilter == null,
                                    onClick = { selectedCoverFilter = null },
                                    label = { Text("All Topics") }
                                )
                                CourseCoverKey.entries.forEach { key ->
                                    FilterChip(
                                        selected = selectedCoverFilter == key,
                                        onClick = {
                                            selectedCoverFilter = if (selectedCoverFilter == key) null else key
                                        },
                                        label = { Text(key.label) }
                                    )
                                }
                            }
                        }
                    }

                    if (filtered.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.AutoStories,
                                title = if (coursesState.data.isEmpty()) "No courses published yet" else "No matching courses",
                                subtitle = if (coursesState.data.isEmpty()) {
                                    "Switch to Teacher mode to publish your first live class and start accepting UPI payments."
                                } else {
                                    "Try clearing your search or selecting All Topics."
                                },
                                actionLabel = if (coursesState.data.isEmpty()) "Switch to Teacher Mode" else null,
                                onAction = if (coursesState.data.isEmpty()) onSwitchToTeacher else null
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { course ->
                            CourseCard(
                                course = course,
                                enrollmentStatus = paymentsByCourse[course.id]?.paymentStatus,
                                onClick = { onCourseClick(course.id) }
                            )
                        }
                    }
                    item { Spacer(modifier = Modifier.height(72.dp)) }
                }
            }
        }
    }
}

@Composable
fun StudentEnrolledScreen(
    coursesState: UiState<List<Course>>,
    paymentsState: UiState<List<PaymentRecord>>,
    onCourseClick: (String) -> Unit,
    onExploreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        when {
            coursesState is UiState.Loading || paymentsState is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            paymentsState is UiState.Error -> {
                Box(modifier = Modifier.padding(20.dp)) {
                    EmptyStateCard(
                        icon = Icons.Filled.CastForEducation,
                        title = "Could not load enrollments",
                        subtitle = paymentsState.message
                    )
                }
            }
            else -> {
                val coursesMap = ((coursesState as? UiState.Success)?.data.orEmpty()).associateBy { it.id }
                val payments = (paymentsState as? UiState.Success)?.data.orEmpty()

                LazyColumn(
                    modifier = Modifier.widthIn(max = 680.dp).fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Text(
                            text = "My Classes",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    if (payments.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.CastForEducation,
                                title = "No enrolled classes yet",
                                subtitle = "Browse live cohorts and pay securely via UPI to unlock live classrooms and lessons.",
                                actionLabel = "Browse Courses",
                                onAction = onExploreClick
                            )
                        }
                    } else {
                        items(payments, key = { it.id }) { payment ->
                            val course = coursesMap[payment.courseId]
                            if (course != null) {
                                CourseCard(
                                    course = course,
                                    enrollmentStatus = payment.paymentStatus,
                                    onClick = { onCourseClick(course.id) }
                                )
                            } else {
                                Surface(
                                    onClick = { onCourseClick(payment.courseId) },
                                    shape = MaterialTheme.shapes.large,
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 2.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = payment.courseTitle,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = "Instructor: ${payment.teacherName} • ${UpiUtils.formatInr(payment.amountInr)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(72.dp)) }
                }
            }
        }
    }
}

@Composable
fun TeacherStudioScreen(
    coursesState: UiState<List<Course>>,
    teacherPaymentsState: UiState<List<PaymentRecord>>,
    onCourseClick: (String) -> Unit,
    onCreateCourseClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val payments = (teacherPaymentsState as? UiState.Success)?.data.orEmpty()
    val verifiedRevenue = payments
        .filter { it.paymentStatus == PaymentStatus.VERIFIED }
        .sumOf { it.amountInr }
    val pendingReviews = payments.count {
        it.paymentStatus == PaymentStatus.SUBMITTED || it.paymentStatus == PaymentStatus.PENDING
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        when (coursesState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Box(modifier = Modifier.padding(20.dp)) {
                    EmptyStateCard(
                        icon = Icons.Filled.CastForEducation,
                        title = "Could not load studio",
                        subtitle = coursesState.message
                    )
                }
            }
            is UiState.Success -> {
                val courses = coursesState.data
                LazyColumn(
                    modifier = Modifier.widthIn(max = 680.dp).fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text(
                                text = "Teacher Studio",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                StudioStatCard(
                                    label = "Courses",
                                    value = courses.size.toString(),
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                StudioStatCard(
                                    label = "Verified UPI",
                                    value = if (verifiedRevenue == 0L) "₹0" else UpiUtils.formatInr(verifiedRevenue),
                                    containerColor = SageContainer,
                                    contentColor = SageEmerald,
                                    modifier = Modifier.weight(1f)
                                )
                                StudioStatCard(
                                    label = "To Review",
                                    value = pendingReviews.toString(),
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    if (courses.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.Add,
                                title = "Launch your first online course",
                                subtitle = "Add your UPI ID, set a fee in ₹, and publish live lessons for students to enroll.",
                                actionLabel = "Create Course",
                                onAction = onCreateCourseClick
                            )
                        }
                    } else {
                        items(courses, key = { it.id }) { course ->
                            CourseCard(
                                course = course,
                                enrollmentStatus = null,
                                onClick = { onCourseClick(course.id) }
                            )
                        }
                    }
                    item { Spacer(modifier = Modifier.height(84.dp)) }
                }
            }
        }
    }
}

@Composable
private fun StudioStatCard(
    label: String,
    value: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = containerColor
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.85f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = contentColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
