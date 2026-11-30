package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.auth.attemptAutoSignIn
import com.example.auth.onGoogleSignInClicked
import com.example.data.PortalSessionStore
import com.example.data.SchoolChatRepository
import com.example.data.model.UserRole
import com.example.notifications.SchoolNotificationHelper
import com.example.ui.components.SchoolChatBrandBadge
import com.example.ui.screens.AdminHomeScreen
import com.example.ui.screens.ClassChatScreen
import com.example.ui.screens.ClassDetailScreen
import com.example.ui.screens.PortalLoginScreen
import com.example.ui.screens.StudentHomeScreen
import com.example.ui.screens.SuperAdminHomeScreen
import com.example.ui.theme.SchoolChatTheme
import com.example.viewmodel.SchoolChatViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

private object Routes {
  const val PORTAL_LOGIN = "portal_login"
  const val SUPER_ADMIN_HOME = "super_admin_home"
  const val ADMIN_HOME = "admin_home"
  const val STUDENT_HOME = "student_home"
  const val CLASS_DETAIL = "class_detail/{classId}"
  const val CLASS_CHAT = "class_chat/{classId}"

  fun classDetail(classId: String) = "class_detail/$classId"

  fun classChat(classId: String) = "class_chat/$classId"
}

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
  val listener = FirebaseAuth.AuthStateListener { auth -> trySend(auth.currentUser) }
  addAuthStateListener(listener)
  awaitClose { removeAuthStateListener(listener) }
}

class MainActivity : ComponentActivity() {
  private val pendingOpenClassId = mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    pendingOpenClassId.value = intent?.getStringExtra(SchoolNotificationHelper.EXTRA_OPEN_CLASS_ID)
    enableEdgeToEdge()
    setContent {
      SchoolChatTheme {
        AppNavigation(
          pendingOpenClassId = pendingOpenClassId.value,
          onConsumePendingOpenClassId = { pendingOpenClassId.value = null },
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    val openClassId = intent.getStringExtra(SchoolNotificationHelper.EXTRA_OPEN_CLASS_ID)
    if (!openClassId.isNullOrBlank()) {
      pendingOpenClassId.value = openClassId
    }
  }
}

@Composable
fun AppNavigation(
  pendingOpenClassId: String? = null,
  onConsumePendingOpenClassId: () -> Unit = {},
  auth: FirebaseAuth = Firebase.auth,
) {
  val observedUser by
    auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
  var optimisticUser by remember(auth) { mutableStateOf<FirebaseUser?>(null) }

  var draftIdentifier by rememberSaveable { mutableStateOf("") }
  var draftPassword by rememberSaveable { mutableStateOf("") }
  var pendingCredentials by remember { mutableStateOf<Pair<String, String>?>(null) }

  LaunchedEffect(observedUser) {
    if (observedUser != null) {
      optimisticUser = null
    } else if (auth.currentUser == null) {
      optimisticUser = null
    }
  }

  val user = observedUser ?: optimisticUser

  if (user == null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isPreAuthLoading by remember { mutableStateOf(false) }
    var preAuthError by remember { mutableStateOf<String?>(null) }
    var autoSignInJob by remember { mutableStateOf<Job?>(null) }
    var isTokenExchangeInProgress by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
      kotlinx.coroutines.delay(250L)
      if (auth.currentUser == null) {
        autoSignInJob =
          attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onSigningIn = { isTokenExchangeInProgress = true },
            onAuthSuccess = {
              autoSignInJob = null
              isTokenExchangeInProgress = false
              optimisticUser = auth.currentUser
            },
            onUnauthenticated = {
              autoSignInJob = null
              isTokenExchangeInProgress = false
            },
            scope = scope,
          )
      }
    }

    fun launchInteractiveGoogleAuth(submitCredentialsAfter: Boolean) {
      preAuthError = null
      isPreAuthLoading = true
      if (submitCredentialsAfter) {
        pendingCredentials = draftIdentifier.trim() to draftPassword.trim()
      } else {
        pendingCredentials = null
      }
      val jobToCancel = if (isTokenExchangeInProgress) null else autoSignInJob
      autoSignInJob = null
      onGoogleSignInClicked(
        context = context,
        credentialManager = credentialManager,
        onAuthSuccess = {
          optimisticUser = auth.currentUser
          if (auth.currentUser == null) {
            isPreAuthLoading = false
            pendingCredentials = null
          }
        },
        onAuthError = { msg ->
          isPreAuthLoading = false
          pendingCredentials = null
          preAuthError = msg
        },
        scope = scope,
        onAuthCancelled = {
          isPreAuthLoading = false
          pendingCredentials = null
        },
        pendingAutoSignInJob = jobToCancel,
      )
    }

    PortalLoginScreen(
      identifier = draftIdentifier,
      onIdentifierChange = {
        draftIdentifier = it
        preAuthError = null
      },
      password = draftPassword,
      onPasswordChange = {
        draftPassword = it
        preAuthError = null
      },
      isLoading = isPreAuthLoading,
      errorMessage = preAuthError,
      onLoginClick = {
        val cleanId = draftIdentifier.trim()
        val cleanPass = draftPassword.trim()
        if (cleanId.isBlank() || cleanPass.isBlank()) {
          preAuthError = "Please enter your login ID and password."
        } else {
          scope.launch {
            isPreAuthLoading = true
            preAuthError = null
            val signedInUser = auth.currentUser ?: runCatching {
              withTimeoutOrNull(4000L) { auth.signInAnonymously().await().user }
            }.getOrNull()
            if (signedInUser != null) {
              pendingCredentials = cleanId to cleanPass
              optimisticUser = signedInUser
            } else {
              isPreAuthLoading = false
              preAuthError = "Unable to connect to server. Please check your internet connection."
            }
          }
        }
      },
      showGoogleFallbackAction = true,
      onGoogleFallbackClick = {
        launchInteractiveGoogleAuth(
          submitCredentialsAfter =
            draftIdentifier.isNotBlank() && draftPassword.isNotBlank(),
        )
      },
    )
  } else {
    key(user.uid) {
      SchoolChatRoot(
        currentUserId = user.uid,
        draftIdentifier = draftIdentifier,
        draftPassword = draftPassword,
        onDraftIdentifierChange = { draftIdentifier = it },
        onDraftPasswordChange = { draftPassword = it },
        pendingCredentials = pendingCredentials,
        onConsumePendingCredentials = { pendingCredentials = null },
        onClearLoginDrafts = {
          draftIdentifier = ""
          draftPassword = ""
          pendingCredentials = null
        },
        pendingOpenClassId = pendingOpenClassId,
        onConsumePendingOpenClassId = onConsumePendingOpenClassId,
      )
    }
  }
}

@Composable
private fun SchoolChatRoot(
  currentUserId: String,
  draftIdentifier: String,
  draftPassword: String,
  onDraftIdentifierChange: (String) -> Unit,
  onDraftPasswordChange: (String) -> Unit,
  pendingCredentials: Pair<String, String>?,
  onConsumePendingCredentials: () -> Unit,
  onClearLoginDrafts: () -> Unit,
  pendingOpenClassId: String?,
  onConsumePendingOpenClassId: () -> Unit,
) {
  val viewModel: SchoolChatViewModel =
    viewModel(
      key = currentUserId,
      factory =
        viewModelFactory {
          initializer {
            val app =
              checkNotNull(this[APPLICATION_KEY]) {
                "APPLICATION_KEY missing from CreationExtras"
              }
            val databaseId = app.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(databaseId)
            val sessionStore = PortalSessionStore(app.applicationContext)
            SchoolChatViewModel(
              appContext = app.applicationContext,
              repository = SchoolChatRepository(db = db, appContext = app.applicationContext),
              sessionStore = sessionStore,
              currentUserId = currentUserId,
            )
          }
        },
    )

  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner, viewModel) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_START -> viewModel.onAppForegroundChanged(true)
        Lifecycle.Event.ON_STOP -> viewModel.onAppForegroundChanged(false)
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val isRestoringSession by viewModel.isRestoringSession.collectAsStateWithLifecycle()
  val portalSession by viewModel.portalSession.collectAsStateWithLifecycle()
  val isAuthenticating by viewModel.isAuthenticating.collectAsStateWithLifecycle()
  val loginError by viewModel.loginError.collectAsStateWithLifecycle()

  if (isRestoringSession) {
    if (pendingCredentials != null) {
      PortalLoginScreen(
        identifier = draftIdentifier,
        onIdentifierChange = onDraftIdentifierChange,
        password = draftPassword,
        onPasswordChange = onDraftPasswordChange,
        isLoading = true,
        errorMessage = null,
        onLoginClick = {},
      )
    } else {
      Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
      ) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            SchoolChatBrandBadge(size = 72.dp)
            Text(
              text = stringResource(R.string.app_name),
              style = MaterialTheme.typography.headlineMedium,
              color = MaterialTheme.colorScheme.onBackground,
            )
            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
          }
        }
      }
    }
    return
  }

  val navController = rememberNavController()
  val initialDestination =
    remember(currentUserId) {
      when (portalSession?.role) {
        UserRole.SUPER_ADMIN -> Routes.SUPER_ADMIN_HOME
        UserRole.ADMIN,
        UserRole.TEACHER -> Routes.ADMIN_HOME
        UserRole.STUDENT -> Routes.STUDENT_HOME
        null -> Routes.PORTAL_LOGIN
      }
    }

  fun navigateToRoleHome(role: UserRole) {
    val destination =
      when (role) {
        UserRole.SUPER_ADMIN -> Routes.SUPER_ADMIN_HOME
        UserRole.ADMIN,
        UserRole.TEACHER -> Routes.ADMIN_HOME
        UserRole.STUDENT -> Routes.STUDENT_HOME
      }
    navController.navigate(destination) {
      popUpTo(0) { inclusive = true }
      launchSingleTop = true
    }
  }

  LaunchedEffect(pendingCredentials) {
    val creds = pendingCredentials ?: return@LaunchedEffect
    onConsumePendingCredentials()
    viewModel.loginPortal(
      identifier = creds.first,
      password = creds.second,
      onSuccess = { role ->
        onClearLoginDrafts()
        navigateToRoleHome(role)
      },
    )
  }

  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = navBackStackEntry?.destination?.route

  LaunchedEffect(portalSession, currentRoute) {
    if (portalSession == null && currentRoute != null && currentRoute != Routes.PORTAL_LOGIN) {
      navController.navigate(Routes.PORTAL_LOGIN) {
        popUpTo(0) { inclusive = true }
      }
    }
  }

  val context = LocalContext.current
  LaunchedEffect(pendingOpenClassId, portalSession, currentRoute) {
    val targetClassId = pendingOpenClassId
    val session = portalSession
    if (!targetClassId.isNullOrBlank() && session != null) {
      SchoolNotificationHelper.cancelClassNotifications(context, targetClassId)
      val homeRoute =
        when (session.role) {
          UserRole.SUPER_ADMIN -> Routes.SUPER_ADMIN_HOME
          UserRole.ADMIN,
          UserRole.TEACHER -> Routes.ADMIN_HOME
          UserRole.STUDENT -> Routes.STUDENT_HOME
        }
      if (session.role == UserRole.STUDENT && targetClassId !in session.enrolledClassIds) {
        if (currentRoute != homeRoute) {
          navController.navigate(homeRoute) {
            popUpTo(0) { inclusive = true }
            launchSingleTop = true
          }
        }
      } else {
        val currentOpenChatId = navBackStackEntry?.arguments?.getString("classId")
        val alreadyViewingTargetChat =
          currentRoute == Routes.CLASS_CHAT && currentOpenChatId == targetClassId
        if (!alreadyViewingTargetChat) {
          if (currentRoute != homeRoute) {
            navController.navigate(homeRoute) {
              popUpTo(0) { inclusive = true }
              launchSingleTop = true
            }
          }
          viewModel.setActiveClass(targetClassId)
          navController.navigate(Routes.classChat(targetClassId)) {
            launchSingleTop = true
          }
        }
      }
      onConsumePendingOpenClassId()
    }
  }

  NavHost(
    navController = navController,
    startDestination = initialDestination,
    enterTransition = { fadeIn(animationSpec = tween(160)) },
    exitTransition = { fadeOut(animationSpec = tween(160)) },
    popEnterTransition = { fadeIn(animationSpec = tween(160)) },
    popExitTransition = { fadeOut(animationSpec = tween(160)) },
  ) {
    composable(Routes.PORTAL_LOGIN) {
      PortalLoginScreen(
        identifier = draftIdentifier,
        onIdentifierChange = {
          onDraftIdentifierChange(it)
          viewModel.clearLoginError()
        },
        password = draftPassword,
        onPasswordChange = {
          onDraftPasswordChange(it)
          viewModel.clearLoginError()
        },
        isLoading = isAuthenticating,
        errorMessage = loginError,
        onLoginClick = {
          viewModel.loginPortal(
            identifier = draftIdentifier,
            password = draftPassword,
            onSuccess = { role ->
              onClearLoginDrafts()
              navigateToRoleHome(role)
            },
          )
        },
      )
    }

    composable(Routes.SUPER_ADMIN_HOME) {
      SuperAdminHomeScreen(
        viewModel = viewModel,
        onOpenClassDetail = { classId ->
          viewModel.setActiveClass(classId)
          navController.navigate(Routes.classDetail(classId))
        },
        onOpenClassChat = { classId ->
          viewModel.setActiveClass(classId)
          navController.navigate(Routes.classChat(classId))
        },
        onLogoutPortal = {
          onClearLoginDrafts()
          navController.navigate(Routes.PORTAL_LOGIN) {
            popUpTo(0) { inclusive = true }
          }
        },
      )
    }

    composable(Routes.ADMIN_HOME) {
      AdminHomeScreen(
        viewModel = viewModel,
        onOpenClassDetail = { classId ->
          viewModel.setActiveClass(classId)
          navController.navigate(Routes.classDetail(classId))
        },
        onOpenClassChat = { classId ->
          viewModel.setActiveClass(classId)
          navController.navigate(Routes.classChat(classId))
        },
        onLogoutPortal = {
          onClearLoginDrafts()
          navController.navigate(Routes.PORTAL_LOGIN) {
            popUpTo(0) { inclusive = true }
          }
        },
      )
    }

    composable(Routes.STUDENT_HOME) {
      StudentHomeScreen(
        viewModel = viewModel,
        onOpenClassChat = { classId ->
          viewModel.setActiveClass(classId)
          navController.navigate(Routes.classChat(classId))
        },
        onLogoutPortal = {
          onClearLoginDrafts()
          navController.navigate(Routes.PORTAL_LOGIN) {
            popUpTo(0) { inclusive = true }
          }
        },
      )
    }

    composable(
      route = Routes.CLASS_DETAIL,
      arguments = listOf(navArgument("classId") { type = NavType.StringType }),
    ) { backStackEntry ->
      val classId = backStackEntry.arguments?.getString("classId").orEmpty()
      ClassDetailScreen(
        classId = classId,
        viewModel = viewModel,
        onBack = { navController.popBackStack() },
        onOpenChat = { cid -> navController.navigate(Routes.classChat(cid)) },
      )
    }

    composable(
      route = Routes.CLASS_CHAT,
      arguments = listOf(navArgument("classId") { type = NavType.StringType }),
    ) { backStackEntry ->
      val classId = backStackEntry.arguments?.getString("classId").orEmpty()
      ClassChatScreen(
        classId = classId,
        viewModel = viewModel,
        onBack = { navController.popBackStack() },
      )
    }
  }
}
