package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.PaymentRecord
import com.example.data.model.PaymentStatus
import com.example.data.model.UiState
import com.example.data.model.UserRole
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PaymentStatusChip
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SageContainer
import com.example.ui.theme.SageEmerald
import com.example.util.UpiUtils

@Composable
fun PaymentsLedgerScreen(
    role: UserRole,
    studentPaymentsState: UiState<List<PaymentRecord>>,
    teacherPaymentsState: UiState<List<PaymentRecord>>,
    isBusy: Boolean,
    onOpenCheckout: (PaymentRecord) -> Unit,
    onOpenCourse: (String) -> Unit,
    onTeacherDecision: (paymentId: String, approve: Boolean, note: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeState = if (role == UserRole.TEACHER) teacherPaymentsState else studentPaymentsState

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        when (activeState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Box(modifier = Modifier.padding(20.dp)) {
                    EmptyStateCard(
                        icon = Icons.Filled.ReceiptLong,
                        title = "Could not load UPI ledger",
                        subtitle = activeState.message
                    )
                }
            }
            is UiState.Success -> {
                val records = activeState.data
                val totalAmount = records
                    .filter { it.paymentStatus == PaymentStatus.VERIFIED }
                    .sumOf { it.amountInr }

                LazyColumn(
                    modifier = Modifier.widthIn(max = 680.dp).fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = if (role == UserRole.TEACHER) "Incoming UPI Payments" else "My UPI Payments",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = SageContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(18.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = if (role == UserRole.TEACHER) "Verified Teaching Revenue" else "Total Verified Fees Paid",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SageEmerald
                                        )
                                        Text(
                                            text = if (totalAmount == 0L) "₹0" else UpiUtils.formatInr(totalAmount),
                                            style = MaterialTheme.typography.displaySmall,
                                            color = SageEmerald
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Filled.AccountBalanceWallet,
                                        contentDescription = null,
                                        tint = SageEmerald,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (records.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.ReceiptLong,
                                title = if (role == UserRole.TEACHER) "No student UPI payments yet" else "No UPI transactions yet",
                                subtitle = if (role == UserRole.TEACHER) {
                                    "When students pay for your courses via UPI, their UTR references will appear here for one-tap verification."
                                } else {
                                    "Enroll in a course via UPI to view receipts and track payment verification."
                                }
                            )
                        }
                    } else {
                        items(records, key = { it.id }) { payment ->
                            PaymentLedgerCard(
                                payment = payment,
                                isTeacherView = role == UserRole.TEACHER,
                                isBusy = isBusy,
                                onOpenCheckout = { onOpenCheckout(payment) },
                                onOpenCourse = { onOpenCourse(payment.courseId) },
                                onApprove = {
                                    onTeacherDecision(payment.id, true, "UPI payment verified")
                                },
                                onDecline = {
                                    onTeacherDecision(payment.id, false, "UTR did not match bank statement")
                                }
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
private fun PaymentLedgerCard(
    payment: PaymentRecord,
    isTeacherView: Boolean,
    isBusy: Boolean,
    onOpenCheckout: () -> Unit,
    onOpenCourse: () -> Unit,
    onApprove: () -> Unit,
    onDecline: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = payment.courseTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isTeacherView) {
                            "Student: ${payment.studentName}"
                        } else {
                            "Instructor: ${payment.teacherName}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = UpiUtils.formatInr(payment.amountInr),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PaymentStatusChip(status = payment.paymentStatus)
                Text(
                    text = "Ref: ${payment.txnRef}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (payment.payeeUpiId.isNotBlank() || !payment.utrNumber.isNullOrBlank()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (payment.payeeUpiId.isNotBlank()) {
                        Text(
                            text = "UPI ID: ${payment.payeeUpiId}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!payment.utrNumber.isNullOrBlank()) {
                        Text(
                            text = "UTR: ${payment.utrNumber}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (!payment.teacherNote.isNullOrBlank()) {
                Text(
                    text = "Note: ${payment.teacherNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isTeacherView && (payment.paymentStatus == PaymentStatus.SUBMITTED || payment.paymentStatus == PaymentStatus.PENDING)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onApprove,
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = SageEmerald),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("verify_payment_button_${payment.id}")
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Verify & Enroll")
                    }
                    OutlinedButton(
                        onClick = onDecline,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("decline_payment_button_${payment.id}")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Decline")
                    }
                }
            } else if (!isTeacherView && payment.paymentStatus == PaymentStatus.PENDING) {
                Button(
                    onClick = onOpenCheckout,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Resume UPI Checkout")
                }
            } else if (!isTeacherView && payment.paymentStatus == PaymentStatus.VERIFIED) {
                OutlinedButton(
                    onClick = onOpenCourse,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Open Classroom")
                }
            }
        }
    }
}
