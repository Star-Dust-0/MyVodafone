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
 * What the app says about privacy, said inside the app.
 *
 * <p>v2.0.0 opened the operator's portal for it, which is a page about their services, not about
 * this app's privacy. The answer needs no network and no sign-in. About has its own sheet now
 * ([AboutSheet]), because it also carries the version and the way to a new build.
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
