package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CastForEducation
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CastForEducation
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.firebase.TutorHubRepository
import com.example.data.firebase.authStateFlow
import com.example.data.model.UiState
import com.example.data.model.UserRole
import com.example.ui.components.RoleSwitchPill
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CourseDetailScreen
import com.example.ui.screens.CreateCourseScreen
import com.example.ui.screens.PaymentsLedgerScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.StudentDiscoverScreen
import com.example.ui.screens.StudentEnrolledScreen
import com.example.ui.screens.TeacherStudioScreen
import com.example.ui.screens.UpiCheckoutSheet
import com.example.ui.theme.TutorHubTheme
import com.example.ui.viewmodel.TutorHubViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

const val ROUTE_DISCOVER = "discover"
const val ROUTE_CLASSES = "classes"
const val ROUTE_PAYMENTS = "payments"
const val ROUTE_PROFILE = "profile"
const val ROUTE_CREATE_COURSE = "create_course"
const val ROUTE_COURSE_DETAIL = "course_detail/{courseId}"

private data class TopDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TutorHubTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            TutorHubMainShell(
                currentUserId = user.uid,
                fallbackDisplayName = user.displayName ?: "Learner"
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TutorHubMainShell(
    currentUserId: String,
    fallbackDisplayName: String
) {
    val viewModel: TutorHubViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                TutorHubViewModel(TutorHubRepository(db), currentUserId)
            }
        }
    )

    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val publishedCoursesState by viewModel.publishedCourses.collectAsStateWithLifecycle()
    val teacherCoursesState by viewModel.teacherCourses.collectAsStateWithLifecycle()
    val studentPaymentsState by viewModel.studentPayments.collectAsStateWithLifecycle()
    val teacherPaymentsState by viewModel.teacherPayments.collectAsStateWithLifecycle()
    val selectedCourseState by viewModel.selectedCourse.collectAsStateWithLifecycle()
    val selectedCourseLessonsState by viewModel.selectedCourseLessons.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val activeCheckoutPaymentId by viewModel.activeCheckoutPaymentId.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val activeRole = profile?.userRole ?: UserRole.STUDENT

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(actionMessage) {
        val msg = actionMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val topDestinations = remember(activeRole) {
        if (activeRole == UserRole.TEACHER) {
            listOf(
                TopDestination(ROUTE_CLASSES, "Studio", Icons.Filled.CastForEducation, Icons.Outlined.CastForEducation),
                TopDestination(ROUTE_DISCOVER, "Catalog", Icons.Filled.Explore, Icons.Outlined.Explore),
                TopDestination(ROUTE_PAYMENTS, "UPI Ledger", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet),
                TopDestination(ROUTE_PROFILE, "Profile", Icons.Filled.Person, Icons.Outlined.Person)
            )
        } else {
            listOf(
                TopDestination(ROUTE_DISCOVER, "Discover", Icons.Filled.Explore, Icons.Outlined.Explore),
                TopDestination(ROUTE_CLASSES, "My Classes", Icons.Filled.CastForEducation, Icons.Outlined.CastForEducation),
                TopDestination(ROUTE_PAYMENTS, "Payments", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet),
                TopDestination(ROUTE_PROFILE, "Profile", Icons.Filled.Person, Icons.Outlined.Person)
            )
        }
    }

    val isTopLevelRoute = topDestinations.any { it.route == currentRoute }

    val studentPayments = (studentPaymentsState as? UiState.Success)?.data.orEmpty()
    val activeCheckoutPayment = remember(studentPayments, activeCheckoutPaymentId) {
        activeCheckoutPaymentId?.let { id -> studentPayments.firstOrNull { it.id == id } }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (isTopLevelRoute) {
                    TopAppBar(
                        title = {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineSmall
                            )
                        },
                        actions = {
                            RoleSwitchPill(
                                activeRole = activeRole,
                                onRoleSelected = { viewModel.switchRole(it) },
                                modifier = Modifier.padding(end = 12.dp)
                            )
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                }
            },
            floatingActionButton = {
                if (isTopLevelRoute && activeRole == UserRole.TEACHER && currentRoute == ROUTE_CLASSES) {
                    ExtendedFloatingActionButton(
                        onClick = { navController.navigate(ROUTE_CREATE_COURSE) },
                        icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                        text = { Text(stringResource(R.string.action_create_course)) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("create_course_fab")
                    )
                }
            },
            bottomBar = {
                if (isTopLevelRoute && !useNavRail) {
                    NavigationBar {
                        topDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isTopLevelRoute && useNavRail) {
                    NavigationRail {
                        topDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_DISCOVER
                    ) {
                        composable(ROUTE_DISCOVER) {
                            StudentDiscoverScreen(
                                coursesState = publishedCoursesState,
                                paymentsState = studentPaymentsState,
                                onCourseClick = { courseId ->
                                    viewModel.selectCourse(courseId)
                                    navController.navigate("course_detail/$courseId")
                                },
                                onSwitchToTeacher = {
                                    viewModel.switchRole(UserRole.TEACHER)
                                    navController.navigate(ROUTE_CLASSES)
                                }
                            )
                        }

                        composable(ROUTE_CLASSES) {
                            if (activeRole == UserRole.TEACHER) {
                                TeacherStudioScreen(
                                    coursesState = teacherCoursesState,
                                    teacherPaymentsState = teacherPaymentsState,
                                    onCourseClick = { courseId ->
                                        viewModel.selectCourse(courseId)
                                        navController.navigate("course_detail/$courseId")
                                    },
                                    onCreateCourseClick = {
                                        navController.navigate(ROUTE_CREATE_COURSE)
                                    }
                                )
                            } else {
                                StudentEnrolledScreen(
                                    coursesState = publishedCoursesState,
                                    paymentsState = studentPaymentsState,
                                    onCourseClick = { courseId ->
                                        viewModel.selectCourse(courseId)
                                        navController.navigate("course_detail/$courseId")
                                    },
                                    onExploreClick = {
                                        navController.navigate(ROUTE_DISCOVER)
                                    }
                                )
                            }
                        }

                        composable(ROUTE_PAYMENTS) {
                            PaymentsLedgerScreen(
                                role = activeRole,
                                studentPaymentsState = studentPaymentsState,
                                teacherPaymentsState = teacherPaymentsState,
                                isBusy = isBusy,
                                onOpenCheckout = { payment ->
                                    viewModel.setActiveCheckoutPayment(payment.id)
                                },
                                onOpenCourse = { courseId ->
                                    viewModel.selectCourse(courseId)
                                    navController.navigate("course_detail/$courseId")
                                },
                                onTeacherDecision = { paymentId, approve, note ->
                                    viewModel.verifyOrRejectPayment(paymentId, approve, note)
                                }
                            )
                        }

                        composable(ROUTE_PROFILE) {
                            ProfileScreen(
                                profile = profile,
                                isBusy = isBusy,
                                onSaveProfile = { name, role, upiId, bio ->
                                    viewModel.saveProfile(name, role, upiId, bio)
                                },
                                onSignedOut = {}
                            )
                        }

                        composable(ROUTE_CREATE_COURSE) {
                            CreateCourseScreen(
                                defaultTeacherName = profile?.displayName ?: fallbackDisplayName,
                                defaultUpiId = profile?.upiId.orEmpty(),
                                isBusy = isBusy,
                                onBack = { navController.popBackStack() },
                                onCreateCourse = { teacherName, upi, title, subject, desc, fee, schedule, meetingUrl, cover ->
                                    viewModel.createCourse(
                                        teacherName = teacherName,
                                        teacherUpiId = upi,
                                        title = title,
                                        subject = subject,
                                        description = desc,
                                        feeInr = fee,
                                        scheduleLabel = schedule,
                                        meetingUrl = meetingUrl,
                                        coverKey = cover,
                                        onCreated = { createdId ->
                                            navController.popBackStack()
                                            viewModel.selectCourse(createdId)
                                            navController.navigate("course_detail/$createdId")
                                        }
                                    )
                                }
                            )
                        }

                        composable(
                            route = ROUTE_COURSE_DETAIL,
                            arguments = listOf(navArgument("courseId") { type = NavType.StringType })
                        ) { entry ->
                            val courseId = entry.arguments?.getString("courseId").orEmpty()
                            LaunchedEffect(courseId) {
                                if (courseId.isNotBlank()) {
                                    viewModel.selectCourse(courseId)
                                }
                            }
                            val paymentForCourse = studentPayments.firstOrNull { it.courseId == courseId }
                            CourseDetailScreen(
                                currentUserId = currentUserId,
                                courseState = selectedCourseState,
                                lessonsState = selectedCourseLessonsState,
                                studentPayment = paymentForCourse,
                                isBusy = isBusy,
                                onBack = { navController.popBackStack() },
                                onInitiatePayment = { course ->
                                    viewModel.initiateEnrollmentOrPayment(
                                        course = course,
                                        studentName = profile?.displayName ?: fallbackDisplayName,
                                        onPaymentReady = { }
                                    )
                                },
                                onOpenCheckout = { payment ->
                                    viewModel.setActiveCheckoutPayment(payment.id)
                                },
                                onAddLesson = { title, summary, duration, order, type, link ->
                                    viewModel.addLesson(courseId, title, summary, duration, order, type, link) {}
                                },
                                onDeleteLesson = { lessonId ->
                                    viewModel.deleteLesson(courseId, lessonId)
                                },
                                onToggleCourseStatus = { course, status ->
                                    viewModel.updateCourseStatus(course, status)
                                },
                                onInfoMessage = { msg -> viewModel.showMessage(msg) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (activeCheckoutPayment != null) {
        UpiCheckoutSheet(
            payment = activeCheckoutPayment,
            isBusy = isBusy,
            onDismiss = { viewModel.setActiveCheckoutPayment(null) },
            onSubmitUtr = { utr, upiResponse ->
                viewModel.submitUpiUtr(
                    paymentId = activeCheckoutPayment.id,
                    utrNumber = utr,
                    upiResponse = upiResponse,
                    onSubmitted = { viewModel.setActiveCheckoutPayment(null) }
                )
            },
            onCancelPayment = {
                viewModel.cancelPendingPayment(activeCheckoutPayment.id)
            },
            onInfoMessage = { msg -> viewModel.showMessage(msg) }
        )
    }
}
