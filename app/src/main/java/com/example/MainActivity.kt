package com.example

import android.graphics.Color
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.update.UpdateDialog
import com.example.update.UpdateManager
import com.example.update.UpdateStatus
import com.example.data.MeshRepository
import com.example.data.local.MeshDatabase
import com.example.data.prefs.MeshPreferences
import com.example.data.remote.MeshSyncEngine
import com.example.data.remote.NetworkMonitor
import com.example.ui.MeshViewModel
import com.example.ui.screens.AUTH_LOG_TAG
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BusinessesScreen
import com.example.ui.screens.CashScreen
import com.example.ui.screens.ClientsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ExpensesScreen
import com.example.ui.screens.NewSaleSheet
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProductsScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SalesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TeamScreen
import com.example.ui.screens.signOutUser
import com.example.ui.theme.MeshBackground
import com.example.ui.theme.MeshHighlight
import com.example.ui.theme.MeshPrimaryContainer
import com.example.ui.theme.MeshSurface
import com.example.ui.theme.MeshTextSecondary
import com.example.ui.theme.MeshTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class MeshTab(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val tag: String,
) {
    HOME("Inicio", Icons.Outlined.Home, Icons.Filled.Home, "tab_inicio"),
    SALES("Ventas", Icons.Outlined.PointOfSale, Icons.Filled.PointOfSale, "tab_ventas"),
    CLIENTS("Clientes", Icons.Outlined.People, Icons.Filled.People, "tab_clientes"),
    CASH("Caja", Icons.Outlined.AccountBalanceWallet, Icons.Filled.AccountBalanceWallet, "tab_caja"),
    REPORTS("Reportes", Icons.Outlined.BarChart, Icons.Filled.BarChart, "tab_reportes"),
}

private enum class SubRoute {
    NONE,
    PRODUCTS,
    EXPENSES,
    EXPENSES_NEW,
    BUSINESSES,
    TEAM,
    NOTIFICATIONS,
    SETTINGS,
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.parseColor("#100E16")),
            navigationBarStyle = SystemBarStyle.dark(Color.parseColor("#191621")),
        )
        setContent {
            MeshTheme {
                MeshRoot()
            }
        }
    }
}

@Composable
private fun MeshRoot() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val updateManager = remember(context.applicationContext) {
        UpdateManager(context.applicationContext)
    }
    val updateStatus by updateManager.status.collectAsStateWithLifecycle()
    val showUpdateDialog by updateManager.showDialog.collectAsStateWithLifecycle()

    LaunchedEffect(updateManager) {
        updateManager.checkForUpdates(manual = false)
    }

    DisposableEffect(lifecycleOwner, updateManager) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                updateManager.onHostResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            val hasUser = auth.currentUser != null
            Log.d(AUTH_LOG_TAG, "[Sesión] AuthStateListener actualizado: authenticated=$hasUser")
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        LaunchedEffect(Unit) {
            Log.d(AUTH_LOG_TAG, "[Navegación] Mostrando AuthScreen")
        }
        AuthScreen(
            onAuthSuccess = {
                val active = Firebase.auth.currentUser
                Log.d(AUTH_LOG_TAG, "[Sesión] Callback onAuthSuccess recibido: hasCurrentUser=${active != null}")
                currentUser = active
            }
        )
    } else {
        key(user.uid) {
            LaunchedEffect(user.uid) {
                Log.d(AUTH_LOG_TAG, "[Navegación] Navegando al panel principal (MeshAppShell)")
            }
            MeshAppShell(
                user = user,
                updateStatus = updateStatus,
                onCheckUpdates = { updateManager.checkForUpdates(manual = true) },
                onOpenUpdateModal = { updateManager.openDialog() },
            )
        }
    }

    if (showUpdateDialog) {
        UpdateDialog(
            status = updateStatus,
            onDismiss = { updateManager.dismissDialog() },
            onCheckAgain = { updateManager.checkForUpdates(manual = true) },
            onUpdateNow = { release -> updateManager.startDownloadAndInstall(release) },
            onRequestPermission = { updateManager.requestInstallPermission() },
            onRetryInstall = { updateManager.retryLaunchInstaller() },
        )
    }
}

@Composable
private fun MeshAppShell(
    user: FirebaseUser,
    updateStatus: UpdateStatus,
    onCheckUpdates: () -> Unit,
    onOpenUpdateModal: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val vm: MeshViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val firestore = FirebaseFirestore.getInstance(databaseId)
                val localDb = MeshDatabase.getInstance(app)
                val dao = localDb.meshDao()
                val syncEngine = MeshSyncEngine(dao, firestore)
                val repository = MeshRepository(dao, firestore, syncEngine)
                val prefs = MeshPreferences(app)
                val networkMonitor = NetworkMonitor(app)
                MeshViewModel(
                    repository = repository,
                    preferences = prefs,
                    networkMonitor = networkMonitor,
                    currentUserId = user.uid,
                    currentUserEmail = user.email.orEmpty(),
                    currentUserName = user.displayName?.takeIf { it.isNotBlank() }
                        ?: user.email?.substringBefore("@")
                        ?: "Usuario",
                    emailVerified = user.isEmailVerified,
                )
            }
        }
    )

    val state by vm.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(vm) {
        vm.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    var currentTab by remember { mutableStateOf(MeshTab.HOME) }
    var subRoute by remember { mutableStateOf(SubRoute.NONE) }
    var showNewSaleSheet by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MeshBackground),
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MeshBackground,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail && subRoute == SubRoute.NONE) {
                    NavigationBar(
                        containerColor = MeshSurface,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        MeshTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.icon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MeshHighlight,
                                    selectedTextColor = MeshHighlight,
                                    indicatorColor = MeshPrimaryContainer,
                                    unselectedIconColor = MeshTextSecondary,
                                    unselectedTextColor = MeshTextSecondary,
                                ),
                                modifier = Modifier.testTag(tab.tag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail && subRoute == SubRoute.NONE) {
                    NavigationRail(
                        containerColor = MeshSurface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        MeshTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.icon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MeshHighlight,
                                    selectedTextColor = MeshHighlight,
                                    indicatorColor = MeshPrimaryContainer,
                                    unselectedIconColor = MeshTextSecondary,
                                    unselectedTextColor = MeshTextSecondary,
                                ),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp),
                    ) {
                        when (subRoute) {
                            SubRoute.PRODUCTS -> ProductsScreen(
                                state = state,
                                onBack = { subRoute = SubRoute.NONE },
                                onSaveProduct = { id, n, sp, cp -> vm.saveProduct(id, n, sp, cp) },
                                onDeleteProduct = { vm.deleteProduct(it) },
                            )
                            SubRoute.EXPENSES, SubRoute.EXPENSES_NEW -> ExpensesScreen(
                                state = state,
                                openAddImmediately = subRoute == SubRoute.EXPENSES_NEW,
                                onBack = { subRoute = SubRoute.NONE },
                                onRegisterExpense = { concept, amount, method, isProdCost, prodName ->
                                    vm.registerExpense(concept, amount, method, isProdCost, productName = prodName)
                                },
                                onDeleteExpense = { vm.deleteExpense(it) },
                            )
                            SubRoute.BUSINESSES -> BusinessesScreen(
                                state = state,
                                onBack = { subRoute = SubRoute.NONE },
                                onSelectBusiness = { vm.selectBusiness(it) },
                                onCreateBusiness = { n, c, p, a -> vm.createBusiness(n, c, p, a) },
                                onUpdateBusiness = { n, c, p, a -> vm.updateBusiness(n, c, p, a) },
                                onRespondInvitation = { inv, accept -> vm.respondInvitation(inv, accept) },
                            )
                            SubRoute.TEAM -> TeamScreen(
                                state = state,
                                onBack = { subRoute = SubRoute.NONE },
                                onInviteWorker = { email, role -> vm.inviteWorker(email, role) },
                                onActivateWorker = { vm.activateWorker(it) },
                                onUpdatePermissions = { m, r, rep, prod, exp, vd, cc ->
                                    vm.updatePermissions(m, r, rep, prod, exp, vd, cc)
                                },
                            )
                            SubRoute.NOTIFICATIONS -> NotificationsScreen(
                                state = state,
                                onBack = { subRoute = SubRoute.NONE },
                                onMarkRead = { vm.markNotificationRead(it) },
                            )
                            SubRoute.SETTINGS -> SettingsScreen(
                                state = state,
                                updateStatus = updateStatus,
                                onCheckUpdates = onCheckUpdates,
                                onOpenUpdateModal = onOpenUpdateModal,
                                onBack = { subRoute = SubRoute.NONE },
                                onSyncNow = { vm.syncNow() },
                                onOpenBusinesses = { subRoute = SubRoute.BUSINESSES },
                                onOpenTeam = { subRoute = SubRoute.TEAM },
                                onSignOut = {
                                    signOutUser(
                                        context = context,
                                        scope = scope,
                                        onBeforeSignOut = { vm.clearOnSignOut() },
                                    )
                                },
                            )
                            SubRoute.NONE -> when (currentTab) {
                                MeshTab.HOME -> DashboardScreen(
                                    state = state,
                                    onOpenNewSale = { showNewSaleSheet = true },
                                    onOpenNewExpense = { subRoute = SubRoute.EXPENSES_NEW },
                                    onOpenProducts = { subRoute = SubRoute.PRODUCTS },
                                    onOpenExpenses = { subRoute = SubRoute.EXPENSES },
                                    onOpenBusinesses = { subRoute = SubRoute.BUSINESSES },
                                    onOpenTeam = { subRoute = SubRoute.TEAM },
                                    onOpenNotifications = { subRoute = SubRoute.NOTIFICATIONS },
                                    onOpenSettings = { subRoute = SubRoute.SETTINGS },
                                    onGoToCash = { currentTab = MeshTab.CASH },
                                    onGoToReports = { currentTab = MeshTab.REPORTS },
                                    onGoToClients = { currentTab = MeshTab.CLIENTS },
                                    onSyncNow = { vm.syncNow() },
                                )
                                MeshTab.SALES -> SalesScreen(
                                    state = state,
                                    onOpenNewSale = { showNewSaleSheet = true },
                                    onOpenProducts = { subRoute = SubRoute.PRODUCTS },
                                    onVoidSale = { sale, reason -> vm.voidSale(sale, reason) },
                                )
                                MeshTab.CLIENTS -> ClientsScreen(
                                    state = state,
                                    onSaveCustomer = { id, n, p, notes -> vm.saveCustomer(id, n, p, notes) },
                                    onRegisterPayment = { cust, amt, method, note ->
                                        vm.registerDebtPayment(cust, amt, method, note)
                                    },
                                    onCreateReminder = { t, b, cid -> vm.createReminder(t, b, cid) },
                                )
                                MeshTab.CASH -> CashScreen(
                                    state = state,
                                    onOpenCash = { cash, yape -> vm.openCashSession(cash, yape) },
                                    onAddMovement = { type, method, amt, concept ->
                                        vm.addCashMovement(type, method, amt, concept)
                                    },
                                    onCloseCash = { cc, cy, note -> vm.closeCashSession(cc, cy, note) },
                                )
                                MeshTab.REPORTS -> ReportsScreen(state = state)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewSaleSheet && state.activeBusiness != null) {
        NewSaleSheet(
            state = state,
            onDismiss = { showNewSaleSheet = false },
            onQuickCreateCustomer = { name, phone, onCreated ->
                vm.saveCustomer(null, name, phone, "", onDone = onCreated)
            },
            onConfirmSale = { customer, items, saleType, paymentMethod, initialPaid ->
                vm.registerSale(customer, items, saleType, paymentMethod, initialPaid)
            },
        )
    }
}
