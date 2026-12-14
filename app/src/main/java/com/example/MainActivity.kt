package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.StudyAiEngine
import com.example.data.model.StudyDates
import com.example.data.model.TaskStatus
import com.example.data.model.TimetableTask
import com.example.data.repository.StudyRepository
import com.example.firebase.authStateFlow
import com.example.firebase.configureAppCheck
import com.example.firebase.signOutUser
import com.example.service.StudyNotificationHelper
import com.example.service.TimerPersistenceStore
import com.example.ui.components.AiStatusBanner
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.FocusTimerScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.InsightsAndMoreScreen
import com.example.ui.screens.OnboardingSyllabusScreen
import com.example.ui.screens.SyllabusAndPracticeScreen
import com.example.ui.screens.TestsScreen
import com.example.ui.screens.TimetableAndRoadmapScreen
import com.example.ui.theme.StudyOsTheme
import com.example.viewmodel.LoadState
import com.example.viewmodel.StudyOsViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private data class StudyNavDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val studyDestinations = listOf(
    StudyNavDestination("home", "Home", Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    StudyNavDestination("plan", "Plan", Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth, "nav_plan"),
    StudyNavDestination("focus", "Focus", Icons.Rounded.Timer, Icons.Outlined.Timer, "nav_focus"),
    StudyNavDestination("syllabus", "Syllabus", Icons.Rounded.MenuBook, Icons.Outlined.MenuBook, "nav_syllabus"),
    StudyNavDestination("tests", "Tests", Icons.Rounded.Assignment, Icons.Outlined.Assignment, "nav_tests"),
    StudyNavDestination("insights", "Insights", Icons.Rounded.Insights, Icons.Outlined.Insights, "nav_insights")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must execute before any Firebase AI Logic or Firestore initialization
        configureAppCheck(this, intent)
        StudyNotificationHelper.ensureChannels(this)
        enableEdgeToEdge()
        setContent {
            StudyOsTheme {
                StudyOsRootApp()
            }
        }
    }
}

@Composable
private fun StudyOsRootApp() {
    val currentUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        val user = currentUser
        if (user == null) {
            AuthScreen(onAuthSuccess = {})
        } else {
            key(user.uid) {
                StudyOsAuthenticatedShell(user = user)
            }
        }
    }
}

@Composable
private fun StudyOsAuthenticatedShell(user: FirebaseUser) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val vm: StudyOsViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val db = FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
                StudyOsViewModel(
                    repository = StudyRepository(db),
                    aiEngine = StudyAiEngine(),
                    timerStore = TimerPersistenceStore(appContext),
                    currentUserId = user.uid,
                    appContext = appContext
                )
            }
        }
    )

    val profileState by vm.profileState.collectAsStateWithLifecycle()
    val subjectsState by vm.subjectsState.collectAsStateWithLifecycle()
    val chaptersState by vm.chaptersState.collectAsStateWithLifecycle()
    val topicsState by vm.topicsState.collectAsStateWithLifecycle()
    val roadmapState by vm.roadmapState.collectAsStateWithLifecycle()
    val timetableState by vm.timetableState.collectAsStateWithLifecycle()
    val sessionsState by vm.sessionsState.collectAsStateWithLifecycle()
    val testsState by vm.testsState.collectAsStateWithLifecycle()
    val weeklyPlansState by vm.weeklyPlansState.collectAsStateWithLifecycle()
    val sleepLogsState by vm.sleepLogsState.collectAsStateWithLifecycle()

    val aiState by vm.aiState.collectAsStateWithLifecycle()
    val syllabusPreview by vm.syllabusPreview.collectAsStateWithLifecycle()
    val selectedAttachments by vm.selectedAttachments.collectAsStateWithLifecycle()
    val reminderStatus by vm.reminderStatus.collectAsStateWithLifecycle()
    val timerSnapshot by vm.timerSnapshot.collectAsStateWithLifecycle()

    val onSignOut: () -> Unit = {
        signOutUser(credentialManager = credentialManager, scope = scope)
    }

    when (val pState = profileState) {
        LoadState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(40.dp))
                    Text(
                        text = "Restoring your Study OS workspace...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        is LoadState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.widthIn(max = 460.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Unable to sync your academic profile",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = pState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = onSignOut) {
                                Text("Sign Out")
                            }
                        }
                    }
                }
            }
        }

        is LoadState.Success -> {
            val profile = pState.data
            if (profile == null || !profile.syllabusConfirmed) {
                OnboardingSyllabusScreen(
                    defaultDisplayName = user.displayName ?: "Student",
                    existingProfile = profile,
                    attachments = selectedAttachments,
                    preview = syllabusPreview,
                    aiState = aiState,
                    onDismissAiBanner = vm::clearAiBanner,
                    onAddFiles = vm::addSyllabusUris,
                    onRemoveAttachment = vm::removeAttachment,
                    onExtractSyllabus = vm::extractCompleteSyllabus,
                    onInitManualEditor = vm::buildManualStarterPreview,
                    onUpdatePreviewSubjects = vm::updatePreviewSubjects,
                    onConfirmPermanentSyllabus = vm::confirmAndSavePermanentSyllabus,
                    onSignOut = onSignOut
                )
            } else {
                val subjects = (subjectsState as? LoadState.Success)?.data.orEmpty()
                val chapters = (chaptersState as? LoadState.Success)?.data.orEmpty()
                val topics = (topicsState as? LoadState.Success)?.data.orEmpty()
                val phases = (roadmapState as? LoadState.Success)?.data.orEmpty()
                val tasks = (timetableState as? LoadState.Success)?.data.orEmpty()
                val sessions = (sessionsState as? LoadState.Success)?.data.orEmpty()
                val tests = (testsState as? LoadState.Success)?.data.orEmpty()
                val weeklyPlans = (weeklyPlansState as? LoadState.Success)?.data.orEmpty()
                val sleepLogs = (sleepLogsState as? LoadState.Success)?.data.orEmpty()

                LaunchedEffect(profile.id, tasks.size) {
                    if (tasks.isNotEmpty()) {
                        vm.syncSmartRemindersNow()
                    }
                }

                val navController = rememberNavController()
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = navBackStackEntry?.destination?.route ?: "home"
                var focusInitialTab by remember { mutableIntStateOf(0) }

                fun navigateTo(route: String) {
                    navController.navigate(route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }

                fun launchStudyTaskInFocus(task: TimetableTask?) {
                    if (task != null) {
                        vm.selectStopwatchContext(
                            subjectId = task.subjectId,
                            subjectName = task.subjectName,
                            chapterId = task.chapterId,
                            chapterName = task.chapterName,
                            topicId = task.topicId,
                            topicName = task.topicName,
                            linkedTaskId = task.id
                        )
                        if (!timerSnapshot.stopwatch.running) {
                            vm.startOrResumeStopwatch()
                        }
                    }
                    focusInitialTab = 0
                    navigateTo("focus")
                }

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 600.dp

                    val contentBody: @Composable (Modifier) -> Unit = { contentModifier ->
                        Column(modifier = contentModifier.fillMaxSize()) {
                            AiStatusBanner(
                                aiState = aiState,
                                onDismiss = vm::clearAiBanner
                            )
                            NavHost(
                                navController = navController,
                                startDestination = "home",
                                modifier = Modifier.weight(1f)
                            ) {
                                composable("home") {
                                    HomeDashboardScreen(
                                        profile = profile,
                                        topics = topics,
                                        tasks = tasks,
                                        sessions = sessions,
                                        tests = tests,
                                        weeklyPlans = weeklyPlans,
                                        onStartStudyingTask = ::launchStudyTaskInFocus,
                                        onOpenStopwatch = {
                                            focusInitialTab = 0
                                            navigateTo("focus")
                                        },
                                        onOpenTimer = {
                                            focusInitialTab = 1
                                            navigateTo("focus")
                                        },
                                        onOpenTodaysPlan = { navigateTo("plan") },
                                        onOpenSyllabus = { navigateTo("syllabus") },
                                        onOpenTests = { navigateTo("tests") },
                                        onCompleteTask = { task ->
                                            vm.updateTaskStatus(task, TaskStatus.COMPLETED, alsoUpdateTopic = true)
                                        }
                                    )
                                }
                                composable("plan") {
                                    TimetableAndRoadmapScreen(
                                        profile = profile,
                                        tasks = tasks,
                                        phases = phases,
                                        weeklyPlans = weeklyPlans,
                                        aiState = aiState,
                                        onGenerateWeeklySchedule = vm::generateWeeklyTimetable,
                                        onStartTaskInTimer = { task -> launchStudyTaskInFocus(task) },
                                        onCompleteTask = { task, markTopic ->
                                            vm.updateTaskStatus(task, TaskStatus.COMPLETED, alsoUpdateTopic = markTopic)
                                        },
                                        onSkipTask = { task ->
                                            vm.updateTaskStatus(task, TaskStatus.SKIPPED, alsoUpdateTopic = false)
                                        },
                                        onRescheduleTask = vm::smartRescheduleTask,
                                        onEditTask = vm::editTask,
                                        onRegenerateRoadmap = vm::regenerateRoadmap
                                    )
                                }
                                composable("focus") {
                                    val todayKey = StudyDates.todayKey()
                                    FocusTimerScreen(
                                        initialModeTab = focusInitialTab,
                                        timerSnapshot = timerSnapshot,
                                        subjects = subjects,
                                        chapters = chapters,
                                        topics = topics,
                                        todayTasks = tasks.filter { it.dateKey == todayKey },
                                        sessions = sessions,
                                        onSelectStopwatchContext = vm::selectStopwatchContext,
                                        onStartStopwatch = vm::startOrResumeStopwatch,
                                        onPauseStopwatch = vm::pauseStopwatch,
                                        onLapStopwatch = vm::recordStopwatchLap,
                                        onResetStopwatch = vm::resetStopwatch,
                                        onStopAndSaveStopwatch = vm::stopAndSaveStopwatchSession,
                                        onSetCountdownPreset = vm::setCountdownPreset,
                                        onUpdateCountdownPrefs = vm::updateCountdownPreferences,
                                        onSelectCountdownContext = vm::selectCountdownContext,
                                        onStartCountdown = vm::startOrResumeCountdown,
                                        onPauseCountdown = vm::pauseCountdown,
                                        onResetCountdown = vm::resetCountdown
                                    )
                                }
                                composable("syllabus") {
                                    SyllabusAndPracticeScreen(
                                        profile = profile,
                                        subjects = subjects,
                                        chapters = chapters,
                                        topics = topics,
                                        onUpdateTopicStatus = vm::updateTopicStatus,
                                        onUpdateTopicChecklist = vm::updateTopicChecklist,
                                        onLogQuestionPractice = vm::logQuestionPractice,
                                        onAddManualChapter = vm::addManualChapter,
                                        onAddManualTopic = vm::addManualTopic,
                                        onDeleteTopic = vm::deleteTopic
                                    )
                                }
                                composable("tests") {
                                    TestsScreen(
                                        profile = profile,
                                        subjects = subjects,
                                        chapters = chapters,
                                        tests = tests,
                                        aiState = aiState,
                                        onCreateAiTest = vm::createAndGenerateAiTest,
                                        onSaveProgress = vm::saveTestProgress,
                                        onSubmitTest = vm::submitTest
                                    )
                                }
                                composable("insights") {
                                    InsightsAndMoreScreen(
                                        profile = profile,
                                        weeklyPlans = weeklyPlans,
                                        tasks = tasks,
                                        sessions = sessions,
                                        topics = topics,
                                        tests = tests,
                                        sleepLogs = sleepLogs,
                                        reminderStatus = reminderStatus,
                                        aiState = aiState,
                                        onGenerateWeeklyReport = vm::generateWeeklyPerformanceReport,
                                        onSaveSleepLog = vm::saveSleepLog,
                                        onUpdateRoutineAndNotifications = vm::updateRoutineAndNotifications,
                                        onSyncRemindersNow = vm::syncSmartRemindersNow,
                                        onRefreshReminderPermissions = vm::refreshReminderPermissionStatus,
                                        onSignOut = onSignOut
                                    )
                                }
                            }
                        }
                    }

                    if (useRail) {
                        Scaffold(contentWindowInsets = WindowInsets.statusBars) { innerPadding ->
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) {
                                NavigationRail(
                                    modifier = Modifier.fillMaxHeight(),
                                    containerColor = MaterialTheme.colorScheme.surface
                                ) {
                                    Spacer(Modifier.height(12.dp))
                                    studyDestinations.forEach { dest ->
                                        val selected = currentRoute == dest.route
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = { navigateTo(dest.route) },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                    contentDescription = dest.label
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = dest.label,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            modifier = Modifier.testTag(dest.testTag)
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    contentBody(Modifier.widthIn(max = 960.dp))
                                }
                            }
                        }
                    } else {
                        Scaffold(
                            contentWindowInsets = WindowInsets.statusBars,
                            bottomBar = {
                                NavigationBar(
                                    windowInsets = WindowInsets.navigationBars,
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 2.dp
                                ) {
                                    studyDestinations.forEach { dest ->
                                        val selected = currentRoute == dest.route
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { navigateTo(dest.route) },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                    contentDescription = dest.label
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = dest.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            modifier = Modifier.testTag(dest.testTag)
                                        )
                                    }
                                }
                            }
                        ) { innerPadding ->
                            contentBody(Modifier.padding(innerPadding))
                        }
                    }
                }
            }
        }
    }
}
