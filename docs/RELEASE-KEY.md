# مفتاح التوقيع الخاص (Release key)

المفتاح `keystore/debug.keystore` **عام**: موجود في هذا المستودع وكلمة مروره `android`.
لو بقيت النسخ المنشورة موقّعة به، يستطيع أي شخص توقيع «تحديث» أو «محرك» مزيّف يجتاز فحوص SpirOS
(مطابقة التوقيع، وصلاحية `com.spiros.app.permission.ENGINE`).

لذلك يعيد CI توقيع كل APK منشور بمفتاح خاص محفوظ كسرّ في GitHub (`tools/sign_release.sh`)،
مع تدوير المفتاح (APK Signature Scheme v3): الهواتف التي عليها النسخة القديمة تتحدث فوقها دون حذف
ولا فقدان بيانات، ومن بعدها لا يقبل أندرويد إلا تحديثات موقّعة بالمفتاح الخاص.

## الإعداد (مرة واحدة، من الهاتف)

1. في GitHub: المستودع ← **Settings** ← **Secrets and variables** ← **Actions** ← **New repository secret**.
2. أضف سرّين:
   - `SPIROS_KEYSTORE_B64`: محتوى ملف keystore بصيغة PKCS12 مرمّزًا بـ base64، والاسم المستعار (alias) فيه `spiros`.
   - `SPIROS_KEYSTORE_PASS`: كلمة مرور الملف والمفتاح (نفس الكلمة للاثنين).
3. ادفع أي تعديل. في سجل خطوة «Name APKs» يجب أن يظهر `Verified using v3 scheme`، ويختفي التحذير
   «Public signing key» من صفحة التشغيل.

## تحذيرات مهمة

- **احتفظ بنسخة احتياطية من المفتاح وكلمة مروره خارج GitHub.** لا يمكن قراءة الأسرار بعد حفظها، وإذا ضاع المفتاح
  فلن يتحدث SpirOS بعد ذلك على أي هاتف إلا بحذفه وإعادة تثبيته (أي ضياع الخزنة).
- لا ترفع ملف المفتاح إلى المستودع أبدًا (`.gitignore` يمنع `*.jks` و`release.keystore`).
- لإنشاء مفتاح بنفسك على حاسوب:
  ```bash
  keytool -genkeypair -storetype PKCS12 -keystore release.p12 -alias spiros \
    -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=SpirOS"
  base64 -w0 release.p12   # هذا هو SPIROS_KEYSTORE_B64
  ```
