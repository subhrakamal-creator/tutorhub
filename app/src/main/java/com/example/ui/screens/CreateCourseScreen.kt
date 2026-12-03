package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.CourseCoverKey
import com.example.util.UpiUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateCourseScreen(
    defaultTeacherName: String,
    defaultUpiId: String,
    isBusy: Boolean,
    onBack: () -> Unit,
    onCreateCourse: (
        teacherName: String,
        teacherUpiId: String,
        title: String,
        subject: String,
        description: String,
        feeInr: Long,
        scheduleLabel: String,
        meetingUrl: String,
        coverKey: CourseCoverKey
    ) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var feeText by remember { mutableStateOf("999") }
    var teacherUpiId by remember(defaultUpiId) { mutableStateOf(defaultUpiId) }
    var scheduleLabel by remember { mutableStateOf("Mon, Wed, Fri • 7:00 PM IST") }
    var meetingUrl by remember { mutableStateOf("") }
    var coverKey by remember { mutableStateOf(CourseCoverKey.MATH) }

    val feeInr = feeText.toLongOrNull() ?: 0L
    val upiValid = feeInr == 0L || UpiUtils.isValidUpiId(teacherUpiId)
    val linkValid = UpiUtils.isValidHttpsUrl(meetingUrl)
    val canSubmit = !isBusy &&
        title.trim().length in 3..100 &&
        subject.trim().length in 2..50 &&
        description.trim().length in 10..800 &&
        feeInr in 0..500_000 &&
        scheduleLabel.trim().length in 3..80 &&
        upiValid &&
        linkValid

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Publish New Course") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(100) },
                    label = { Text("Course Title *") },
                    placeholder = { Text("e.g. JEE Calculus Live Bootcamp") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("course_title_input")
                )

                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it.take(50) },
                    label = { Text("Subject *") },
                    placeholder = { Text("e.g. Mathematics, Python, Spoken English") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("course_subject_input")
                )

                Text(
                    text = "Course Cover Style",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CourseCoverKey.entries.forEach { key ->
                        FilterChip(
                            selected = coverKey == key,
                            onClick = { coverKey = key },
                            label = { Text(key.label) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = feeText,
                        onValueChange = { feeText = it.filter(Char::isDigit).take(6) },
                        label = { Text("Fee (INR) *") },
                        leadingIcon = { Icon(Icons.Filled.CurrencyRupee, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("course_fee_input")
                    )
                    OutlinedTextField(
                        value = scheduleLabel,
                        onValueChange = { scheduleLabel = it.take(80) },
                        label = { Text("Live Schedule *") },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f)
                    )
                }

                OutlinedTextField(
                    value = teacherUpiId,
                    onValueChange = { teacherUpiId = it.take(80) },
                    label = { Text(if (feeInr > 0) "Your Receiving UPI ID *" else "UPI ID (optional for free)") },
                    placeholder = { Text("e.g. mentor@okicici") },
                    leadingIcon = { Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null) },
                    isError = !upiValid,
                    supportingText = {
                        if (!upiValid) {
                            Text("Required for paid courses (e.g. yourname@okaxis)")
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("course_upi_input")
                )

                OutlinedTextField(
                    value = meetingUrl,
                    onValueChange = { meetingUrl = it.take(300) },
                    label = { Text("Live Classroom Link (optional https://)") },
                    placeholder = { Text("https://meet.google.com/abc-defg-hij") },
                    isError = !linkValid,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(800) },
                    label = { Text("Curriculum Description (min 10 chars) *") },
                    placeholder = { Text("Describe what students will learn, batch size, and outcomes.") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth().testTag("course_description_input")
                )

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = {
                        onCreateCourse(
                            defaultTeacherName,
                            teacherUpiId,
                            title,
                            subject,
                            description,
                            feeInr,
                            scheduleLabel,
                            meetingUrl,
                            coverKey
                        )
                    },
                    enabled = canSubmit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("publish_course_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text(if (isBusy) "Publishing..." else "Publish Course")
                }
            }
        }
    }
}
