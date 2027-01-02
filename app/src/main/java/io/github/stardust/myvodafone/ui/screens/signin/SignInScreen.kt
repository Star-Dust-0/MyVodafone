package io.github.stardust.myvodafone.ui.screens.signin

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.stardust.myvodafone.BuildConfig
import io.github.stardust.myvodafone.R
import io.github.stardust.myvodafone.core.format.PhoneNumbers
import io.github.stardust.myvodafone.core.security.SavedAccountMeta
import io.github.stardust.myvodafone.core.theme.VfTheme
import io.github.stardust.myvodafone.domain.model.LineType
import io.github.stardust.myvodafone.ui.components.IconBubble
import io.github.stardust.myvodafone.ui.components.RowDivider
import io.github.stardust.myvodafone.ui.components.VfCard

/**
 * The sign-in screen: the numbers the app remembers, the number and password the person types, an
 * optional name for the line, and the two ways in.
 *
 * <p>A saved number is one tap: when the app still holds its session it opens straight away, and
 * when it does not it fills the number and the name and puts the cursor in the password field, so a
 * returning person types a password and nothing else. The password is never stored, so it is always
 * asked for.
 *
 * <p>The keyboard moves the way a person expects: Next goes to the password, Done signs in. A failure
 * is written under the fields and leaves what was typed alone, so a wrong password is one correction
 * rather than a page rebuilt from scratch.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignInScreen(
    busy: Boolean,
    failure: String?,
    diagnostics: String,
    showDiagnostics: Boolean,
    rememberMe: Boolean,
    savedAccounts: List<SavedAccountMeta>,
    activeSessionIds: Set<String>,
    /** The line whose session just ended, when the app arrived here because of one. */
    prefillAccount: SavedAccountMeta? = null,
    onPrefillConsumed: () -> Unit = {},
    /** A newer release is out, said as a dot on the menu rather than a dialog. */
    updateBadge: Boolean = false,
    onSignIn: (phone: String, password: String, label: String) -> Unit,
    onRememberMeChanged: (Boolean) -> Unit,
    onBrowserSignIn: (phone: String) -> Unit,
    onForgotPassword: () -> Unit,
    onSignUp: () -> Unit,
    onToggleDiagnostics: () -> Unit,
    onSelectSavedAccount: (SavedAccountMeta) -> Unit,
    onRenameSavedAccount: (id: String, label: String) -> Unit,
    onRemoveSavedAccount: (id: String) -> Unit,
    onOpenAbout: () -> Unit,
    onOpenUpdate: () -> Unit
) {
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var reveal by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var managing by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<SavedAccountMeta?>(null) }
    val passwordFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    val submit = {
        keyboard?.hide()
        if (!busy) onSignIn(phone.trim(), password, label.trim())
    }

    // One tap on a saved number: straight in when its session is still open, otherwise the number
    // and the name are filled in and the cursor goes to the password.
    val useSaved: (SavedAccountMeta) -> Unit = { saved ->
        if (saved.id in activeSessionIds) {
            onSelectSavedAccount(saved)
        } else {
            phone = saved.phone
            label = saved.label
            password = ""
            reveal = false
            passwordFocus.requestFocus()
        }
    }

    // A session that ended lands here with its number ready: the person types a password and nothing
    // else, and the cursor is already where it needs to be.
    LaunchedEffect(prefillAccount?.id) {
        val prefill = prefillAccount ?: return@LaunchedEffect
        phone = prefill.phone
        label = prefill.label
        password = ""
        reveal = false
        onPrefillConsumed()
        // The field has to be drawn before it can take the cursor.
        withFrameNanos { }
        runCatching { passwordFocus.requestFocus() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(56.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // The operator's own mark: the asset carries its red disc itself, so nothing is drawn behind it.
            Image(
                painter = painterResource(R.drawable.ic_vodafone_logo),
                contentDescription = "Vodafone",
                modifier = Modifier.size(54.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text("My Vodafone", style = MaterialTheme.typography.titleLarge)
                Text(
                    "حسابك في ڤودافون مصر",
                    style = MaterialTheme.typography.bodySmall,
                    color = VfTheme.colors.weak
                )
            }
            Spacer(Modifier.weight(1f))
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    if (updateBadge) {
                        BadgedBox(badge = { Badge() }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "المزيد")
                        }
                    } else {
                        Icon(Icons.Filled.MoreVert, contentDescription = "المزيد")
                    }
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("عن التطبيق") },
                        leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onOpenAbout()
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text("تحديث التطبيق")
                                if (updateBadge) {
                                    Text(
                                        "تحديث جديد متاح",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        },
                        leadingIcon = { Icon(Icons.Filled.SystemUpdate, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onOpenUpdate()
                        }
                    )
                }
            }
        }
        Spacer(Modifier.height(38.dp))
        Text("تسجيل الدخول", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(5.dp))
        Text(
            "ادخل برقم موبايلك وكلمة المرور بتاعة حسابك.",
            style = MaterialTheme.typography.bodyMedium,
            color = VfTheme.colors.weak
        )
        if (savedAccounts.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            SavedAccountsCard(
                accounts = savedAccounts,
                activeSessionIds = activeSessionIds,
                onUse = useSaved,
                onManage = { managing = true }
            )
            Spacer(Modifier.height(18.dp))
            OrDivider()
        }
        Spacer(Modifier.height(22.dp))
        OutlinedTextField(
            value = phone,
            onValueChange = { typed -> phone = typed.filter { it.isDigit() }.take(11) },
            label = { Text("رقم الموبايل") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { passwordFocus.requestFocus() }),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("كلمة المرور") },
            singleLine = true,
            visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            trailingIcon = {
                IconButton(onClick = { reveal = !reveal }) {
                    Icon(
                        imageVector = if (reveal) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (reveal) "إخفاء كلمة المرور" else "إظهار كلمة المرور"
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(passwordFocus)
        )
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = label,
            onValueChange = { label = it.take(24) },
            label = { Text("اسم الخط (اختياري)") },
            placeholder = { Text("خطي، راوتر البيت، شريحة الداتا") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = rememberMe, onCheckedChange = onRememberMeChanged)
            Spacer(Modifier.width(6.dp))
            Text("تذكرني", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onForgotPassword) { Text("نسيت كلمة المرور؟") }
        }
        if (failure != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = failure,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(VfTheme.colors.soft, MaterialTheme.shapes.small)
                    .padding(12.dp)
            )
            if (BuildConfig.DEBUG && diagnostics.isNotEmpty()) {
                TextButton(onClick = onToggleDiagnostics) { Text("تفاصيل المحاولة", fontSize = 12.sp) }
            }
            if (showDiagnostics && diagnostics.isNotEmpty()) {
                Text(
                    text = diagnostics,
                    style = MaterialTheme.typography.labelSmall,
                    color = VfTheme.colors.weak,
                    textAlign = TextAlign.Start,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(VfTheme.colors.soft, MaterialTheme.shapes.small)
                        .padding(10.dp)
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        Button(
            onClick = submit,
            enabled = !busy && PhoneNumbers.isMobile(phone) && password.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Text("تسجيل الدخول", style = MaterialTheme.typography.labelLarge)
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = { onBrowserSignIn(phone.trim()) },
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text("الدخول عبر متصفح التطبيق")
        }
        TextButton(onClick = onSignUp, modifier = Modifier.fillMaxWidth()) {
            Text("تسجيل حساب جديد على موقع ڤودافون")
        }
        Spacer(Modifier.height(28.dp))
    }

    if (managing) {
        ManageSavedAccountsSheet(
            accounts = savedAccounts,
            activeSessionIds = activeSessionIds,
            onRename = { account ->
                managing = false
                renaming = account
            },
            onRemove = onRemoveSavedAccount,
            onDismiss = { managing = false }
        )
    }

    val editing = renaming
    if (editing != null) {
        var draft by remember(editing.id) { mutableStateOf(editing.label) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("اسم الخط") },
            text = {
                Column {
                    Text(
                        PhoneNumbers.format(editing.phone),
                        style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                        color = VfTheme.colors.weak
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it.take(24) },
                        label = { Text("الاسم") },
                        placeholder = { Text("خطي، راوتر البيت، شريحة الداتا") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameSavedAccount(editing.id, draft)
                    renaming = null
                }) { Text("حفظ") }
            },
            dismissButton = {
                TextButton(onClick = { renaming = null }) { Text("إلغاء") }
            }
        )
    }
}

/** The card of remembered numbers, with the way to manage them at its head. */
@Composable
private fun SavedAccountsCard(
    accounts: List<SavedAccountMeta>,
    activeSessionIds: Set<String>,
    onUse: (SavedAccountMeta) -> Unit,
    onManage: () -> Unit
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "الأرقام المحفوظة",
                style = MaterialTheme.typography.titleSmall,
                color = VfTheme.colors.weak
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onManage) { Text("إدارة") }
        }
        Spacer(Modifier.height(4.dp))
        VfCard {
            for ((index, account) in accounts.withIndex()) {
                if (index > 0) RowDivider()
                SavedAccountRow(
                    account = account,
                    active = account.id in activeSessionIds,
                    onClick = { onUse(account) }
                )
            }
        }
    }
}

@Composable
private fun SavedAccountRow(
    account: SavedAccountMeta,
    active: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBubble(
            icon = if (account.lineType == LineType.DATA_SIM) Icons.Filled.SimCard else Icons.Filled.PhoneAndroid,
            size = 38
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp)
        ) {
            Text(
                text = account.label.ifBlank { PhoneNumbers.format(account.phone) },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = PhoneNumbers.format(account.phone) + " · " + lineTypeName(account.lineType),
                style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                color = VfTheme.colors.weak,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (active) {
            Icon(
                Icons.Filled.CheckCircle,
                contentDescription = "جلسة نشطة",
                tint = VfTheme.colors.healthy,
                modifier = Modifier.size(20.dp)
            )
        } else {
            Icon(
                Icons.Filled.VpnKey,
                contentDescription = "محتاج كلمة المرور",
                tint = VfTheme.colors.weak,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** The line between the saved numbers and the form: "or sign in with another number". */
@Composable
private fun OrDivider() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(modifier = Modifier.weight(1f), color = VfTheme.colors.stroke)
        Text(
            "أو سجّل دخول برقم تاني",
            style = MaterialTheme.typography.labelSmall,
            color = VfTheme.colors.weak,
            modifier = Modifier.padding(horizontal = 10.dp)
        )
        HorizontalDivider(modifier = Modifier.weight(1f), color = VfTheme.colors.stroke)
    }
}

/** The sheet behind "إدارة": rename a number, or drop it from the list. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManageSavedAccountsSheet(
    accounts: List<SavedAccountMeta>,
    activeSessionIds: Set<String>,
    onRename: (SavedAccountMeta) -> Unit,
    onRemove: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState()
    var confirmingRemoval by remember { mutableStateOf<SavedAccountMeta?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp)
        ) {
            Text("إدارة الأرقام المحفوظة", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                "الأرقام بس هي المحفوظة. كلمة المرور مش متخزّنة، وهتتطلب كل مرة تدخل.",
                style = MaterialTheme.typography.bodySmall,
                color = VfTheme.colors.weak
            )
            Spacer(Modifier.height(12.dp))
            for ((index, account) in accounts.withIndex()) {
                if (index > 0) RowDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            account.label.ifBlank { PhoneNumbers.format(account.phone) },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            PhoneNumbers.format(account.phone) +
                                if (account.id in activeSessionIds) " · جلسة نشطة" else "",
                            style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                            color = VfTheme.colors.weak
                        )
                    }
                    IconButton(onClick = { onRename(account) }) {
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = "تعديل الاسم",
                            tint = VfTheme.colors.weak
                        )
                    }
                    IconButton(onClick = { confirmingRemoval = account }) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "حذف الرقم",
                            tint = VfTheme.colors.weak
                        )
                    }
                }
            }
            if (accounts.isEmpty()) {
                Text(
                    "مفيش أرقام محفوظة.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VfTheme.colors.weak,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onDismiss) { Text("تمام") }
            }
        }
    }

    // A delete is not a thing a stray thumb should be able to do.
    val removing = confirmingRemoval
    if (removing != null) {
        AlertDialog(
            onDismissRequest = { confirmingRemoval = null },
            title = { Text("حذف الرقم؟") },
            text = {
                Text(
                    PhoneNumbers.format(removing.phone) + " هيتشال من الأرقام المحفوظة" +
                        if (removing.id in activeSessionIds) "، وجلسته هتتقفل." else "."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmingRemoval = null
                    onRemove(removing.id)
                }) { Text("حذف") }
            },
            dismissButton = {
                TextButton(onClick = { confirmingRemoval = null }) { Text("إلغاء") }
            }
        )
    }
}

/** What kind of line this is, in the words the person uses for it. */
private fun lineTypeName(type: LineType): String = when (type) {
    LineType.DATA_SIM -> "شريحة داتا"
    LineType.POSTPAID -> "خط فاتورة"
    LineType.PREPAID_BALANCE_ONLY -> "خط مسبق الدفع"
    LineType.FLEX -> "موبايل"
}
