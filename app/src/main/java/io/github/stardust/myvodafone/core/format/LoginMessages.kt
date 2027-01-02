package io.github.stardust.myvodafone.core.format

import io.github.stardust.myvodafone.data.LoginError

/** What each failure means, in the words the screen shows. */
object LoginMessages {

    @JvmStatic
    fun of(error: LoginError?): String? = when (error) {
        null -> null
        LoginError.NUMBER -> "الرقم مش مظبوط. اكتب رقم موبايل مصري من 11 رقم يبدأ بـ01."
        LoginError.PASSWORD -> "الرقم أو كلمة المرور مش صح. جرّب تاني."
        LoginError.NETWORK -> "مفيش اتصال بالنت دلوقتي. اتأكد من الشبكة وجرب تاني."
        LoginError.SITE -> "الموقع رد بشكل مختلف عن المعتاد. جرب تاني بعد شوية."
        LoginError.SERVER -> "الموقع نفسه فيه مشكلة دلوقتي. جرب تاني بعد شوية."
        LoginError.BLOCKED -> "الموقع رافض الطلبات المباشرة من التطبيق. جرّب «الدخول عبر متصفح التطبيق»."
        LoginError.SESSION -> "الصفحة ضيّعت الجلسة قبل ما الدخول يكتمل. جرب تاني."
        LoginError.SESSION_EXPIRED -> "انتهت جلستك مع ڤودافون. سجّل دخولك تاني لتحديث البيانات."
    }
}
