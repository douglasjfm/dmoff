package douglasltda.dev.offcalls

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import douglasltda.dev.offcalls.ui.theme.OffCallsTheme

class MainActivity : AppCompatActivity() {
    private val prefs by lazy { getSharedPreferences("off_calls_prefs", Context.MODE_PRIVATE) }

    private var currentScreen by mutableStateOf("main")

    // --- Permission Launchers ---

    // Launcher for READ_CONTACTS (needed to filter calls)
    private val requestContactsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            // Once contacts granted, we usually need the Role as well
            checkAndRequestRole()
        } else {
            Toast.makeText(this, getString(R.string.str_msg_permissao_req), Toast.LENGTH_LONG).show()
        }
    }

    // Launcher for the Default Call Screening Role
    private val requestRoleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            Toast.makeText(this, getString(R.string.str_msg_permissao), Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        verifyPermissionsOnStartup()
        setContent {
            OffCallsTheme {
                MainAppContainer()
            }
        }
    }

    private fun verifyPermissionsOnStartup() {
        val roleManager = getSystemService(Context.ROLE_SERVICE) as RoleManager
        val hasContacts = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        val hasRole = roleManager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)

        if (prefs.getBoolean(getString(R.string.str_apppref_key_blocker), false) && (!hasContacts || !hasRole)) {
            prefs.edit().putBoolean(getString(R.string.str_apppref_key_blocker), false).apply()
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun MainAppContainer() {
        var showMenu by remember { mutableStateOf(false) }

        BackHandler(enabled = currentScreen != "main") {
            currentScreen = "main"
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(getString(R.string.app_name)) },
                    actions = {
                        IconButton(onClick = { showMenu = !showMenu }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Menu")
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(getString(R.string.str_menu_perms)) },
                                onClick = {
                                    showMenu = false
                                    currentScreen = "permissions"
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(getString(R.string.str_menu_about)) },
                                onClick = {
                                    showMenu = false
                                    currentScreen = "about"
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(getString(R.string.str_menu_share)) },
                                onClick = {
                                    showMenu = false
                                    shareApp()
                                }
                            )
                        }
                    }
                )
            }
        ) { padding ->
            Box(modifier = Modifier.padding(padding)) {
                when (currentScreen) {
                    "main" -> MainScreen()
                    "permissions" -> PermissionsScreen()
                    "about" -> AboutScreen()
                }
            }
        }
    }

    @Composable
    fun MainScreen() {
        val roleManager = getSystemService(Context.ROLE_SERVICE) as RoleManager
        val hasContacts = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        val isRoleHeld = roleManager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
        val allPermissionsGranted = hasContacts && isRoleHeld

        // Use derivedState to keep UI synced with SharedPreferences
        var isBlockerEnabled by remember {
            mutableStateOf(prefs.getBoolean(getString(R.string.str_apppref_key_blocker), false) && allPermissionsGranted)
        }
        val iCounter = prefs.getInt(getString(R.string.str_apppref_key_counter), 0)

        Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = getString(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
            // Display Version
            Text(
                text = getString(R.string.str_versao, getAppVersionName()),
                style = MaterialTheme.typography.labelSmall,
                color = Color.Gray,
                modifier = Modifier.padding(top = 1.dp)
            )
            Text(
                text = if (isBlockerEnabled) getString(R.string.str_hab) else getString(R.string.str_desab),
                color = if (isBlockerEnabled) Color(0xFF4CAF50) else Color.Red
            )
            Spacer(modifier = Modifier.height(24.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val sEnabled = if (isBlockerEnabled) getString(R.string.str_desabilitar) else getString(R.string.str_habilitar)
                Text(getString(R.string.str_swit_desc, sEnabled))
                Spacer(modifier = Modifier.width(16.dp))
                Switch(
                    checked = isBlockerEnabled,
                    onCheckedChange = { isChecked ->
                        if (isChecked) {
                            handleEnableBlocker {
                                isBlockerEnabled = true
                            }
                        } else {
                            isBlockerEnabled = false
                            prefs.edit().putBoolean(getString(R.string.str_apppref_key_blocker), false).apply()
                            prefs.edit().putInt(getString(R.string.str_apppref_key_counter), 0).apply()
                        }
                    }
                )
            }
            if (isBlockerEnabled) {
                Text(getString(R.string.str_bloqueios_cont, iCounter), modifier = Modifier.padding(top = 16.dp))
            } else {
                Text(getString(R.string.str_bloqueios_na), modifier = Modifier.padding(top = 16.dp))
                if (!allPermissionsGranted) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = { currentScreen = "permissions" }) {
                        Text(getString(R.string.str_btn_verify_permissions))
                    }
                }
                prefs.edit().putInt(getString(R.string.str_apppref_key_counter), 0).apply()
            }
        }

        // Explains, at the bottom of the screen, what the current switch state means
        Text(
            text = if (isBlockerEnabled) getString(R.string.str_hint_enabled) else getString(R.string.str_hint_disabled),
            style = MaterialTheme.typography.bodySmall,
            color = Color.Gray,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 32.dp, vertical = 24.dp)
        )
        }
    }

    // --- Logic Helpers ---

    private fun handleEnableBlocker(onSuccess: () -> Unit) {
        // 1. Check Contacts Permission
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED) {
            requestContactsLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
        // 2. Check Role
        else if (checkAndRequestRole()) {
            // If role is already held
            prefs.edit().putBoolean(getString(R.string.str_apppref_key_blocker), true).apply()
            onSuccess()
        }
    }

    private fun shareApp() {
        val message = getString(R.string.str_share_message, getString(R.string.str_play_store_url))
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        startActivity(Intent.createChooser(sendIntent, getString(R.string.str_share_chooser)))
    }

    private fun checkAndRequestRole(): Boolean {
        val roleManager = getSystemService(Context.ROLE_SERVICE) as RoleManager
        val isRoleHeld = roleManager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
        return if (!isRoleHeld) {
            val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
            requestRoleLauncher.launch(intent)
            false
        } else {
            true
        }
    }

    // --- Permissions Screen ---

    @Composable
    fun PermissionsScreen() {
        val roleManager = getSystemService(Context.ROLE_SERVICE) as RoleManager
        val hasContacts = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        val isRoleHeld = roleManager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Text(getString(R.string.str_perm_title), style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(16.dp))

            PermissionItem(
                title = getString(R.string.str_perm_contacts),
                isGranted = hasContacts,
                onClick = { if (!hasContacts) requestContactsLauncher.launch(Manifest.permission.READ_CONTACTS) }
            )
            PermissionItem(
                title = getString(R.string.str_perm_role),
                isGranted = isRoleHeld,
                onClick = { if (!isRoleHeld) checkAndRequestRole() }
            )

            Spacer(modifier = Modifier.weight(1f))
            Button(
                onClick = { currentScreen = "main" },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(getString(android.R.string.ok))
            }
        }
    }

    @Composable
    fun PermissionItem(title: String, isGranted: Boolean, onClick: () -> Unit) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(
                selected = isGranted,
                onClick = onClick
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = if (isGranted) getString(R.string.str_status_granted) else getString(R.string.str_status_pending),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isGranted) Color(0xFF4CAF50) else Color.Red
                )
            }
        }
    }

    // --- About Screen ---

    @Composable
    fun AboutScreen() {
        val sourceUrl = stringResource(R.string.str_policy_source_url)
        val linkStyles = TextLinkStyles(
            style = SpanStyle(
                color = MaterialTheme.colorScheme.primary,
                textDecoration = TextDecoration.Underline
            )
        )
        val sourceText = buildAnnotatedString {
            append(stringResource(R.string.str_policy_source))
            append(" ")
            withLink(LinkAnnotation.Url(sourceUrl, linkStyles)) { append(sourceUrl) }
            append(".")
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            // The policy text scrolls; the OK button stays visible
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
                Text(
                    stringResource(R.string.str_versao, getAppVersionName()),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.Gray
                )

                Text(stringResource(R.string.str_policy_title), style = MaterialTheme.typography.titleLarge)
                stringArrayResource(R.array.arr_policy_privacy).forEach { paragraph ->
                    Text(paragraph, style = MaterialTheme.typography.bodyMedium)
                }

                Text(stringResource(R.string.str_policy_commitment_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.str_policy_commitment_intro), style = MaterialTheme.typography.bodyMedium)
                stringArrayResource(R.array.arr_policy_commitment).forEach { item ->
                    Text(
                        item,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = 16.dp)
                    )
                }

                Text(sourceText, style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.str_policy_effective), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.str_policy_revised), style = MaterialTheme.typography.bodySmall)
            }

            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = { currentScreen = "main" },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(android.R.string.ok))
            }
        }
    }

    private fun getAppVersionName(): String {
        return try {
            val packageInfo = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0)
            }
            packageInfo.versionName ?: "Unknown"
        } catch (e: Exception) {
            "N/A"
        }
    }
}
