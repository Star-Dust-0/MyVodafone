package io.github.stardust.myvodafone.ui.screens.signin

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.stardust.myvodafone.BuildConfig
import io.github.stardust.myvodafone.R
import io.github.stardust.myvodafone.core.format.PhoneNumbers
import io.github.stardust.myvodafone.core.theme.VfTheme

/**
 * The sign-in screen: the number and password the person types, an optional name for the line, and
 * the two ways in.
 *
 * <p>The keyboard moves the way a person expects: Next goes to the password, Done signs in. A failure
 * is written under the fields and leaves what was typed alone, so a wrong password is one correction
 * rather than a page rebuilt from scratch.
 */
@Composable
fun SignInScreen(
    busy: Boolean,
    failure: String?,
    diagnostics: String,
    showDiagnostics: Boolean,
    rememberMe: Boolean,
    onSignIn: (phone: String, password: String, label: String) -> Unit,
    onRememberMeChanged: (Boolean) -> Unit,
    onBrowserSignIn: (phone: String) -> Unit,
    onForgotPassword: () -> Unit,
    onSignUp: () -> Unit,
    onToggleDiagnostics: () -> Unit
) {
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var reveal by remember { mutableStateOf(false) }
    val passwordFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    val submit = {
        keyboard?.hide()
        if (!busy) onSignIn(phone.trim(), password, label.trim())
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(56.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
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
        }
        Spacer(Modifier.height(38.dp))
        Text("تسجيل الدخول", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(5.dp))
        Text(
            "ادخل برقم موبايلك وكلمة المرور بتاعة حسابك.",
            style = MaterialTheme.typography.bodyMedium,
            color = VfTheme.colors.weak
        )
        Spacer(Modifier.height(28.dp))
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
}
