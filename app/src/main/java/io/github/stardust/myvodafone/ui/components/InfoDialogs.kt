package io.github.stardust.myvodafone.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.stardust.myvodafone.core.theme.VfTheme

/**
 * The two things the app says about itself, said inside the app.
 *
 * <p>v2.0.0 opened the operator's portal for both, which is a page about their services, not about
 * this app's privacy or this build's version. Neither answer needs a network or a sign-in.
 */
@Composable
fun PrivacyDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("تمام") } },
        title = { Text("المساعدة والخصوصية") },
        text = {
            Column {
                Text(
                    "بيانات الدخول بتتبعت لڤودافون نفسها وقت تسجيل الدخول بس، والتطبيق مابيخزّنش " +
                        "كلمة المرور في أي مكان.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "الجلسة بتتخزّن مشفّرة بمفتاح الجهاز (Android Keystore)، وبتتمسح لما تسجّل خروج.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "التطبيق بيقرا بيانات خطك بس. أي تغيير في الحساب - شحن، تحويل، اشتراك - بيتم على " +
                        "موقع ڤودافون نفسه جوه التطبيق، مش من خلال طلبات بيعملها التطبيق.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "مفيش أي بيانات بتتبعت لأي مكان تاني.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VfTheme.colors.weak
                )
            }
        }
    )
}

@Composable
fun AboutDialog(version: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("تمام") } },
        title = { Text("عن التطبيق") },
        text = {
            Column {
                Text("My Vodafone", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    "تطبيق غير رسمي بيقرا بيانات خطك من موقع ڤودافون مصر ويعرضها في مكان واحد. " +
                        "مش تابع لڤودافون ومش بديل عن موقعها.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "الإصدار v$version",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VfTheme.colors.weak
                )
            }
        }
    )
}
