# Sanam AI — Android Starter Project

یہ ایک ابتدائی Native Android پروجیکٹ ہے، مکمل Gemini-powered اسسٹنٹ ابھی نہیں۔

## Android Studio میں چلانے کا طریقہ
1. Android Studio انسٹال کریں۔
2. اس ZIP کو Extract کریں۔
3. Android Studio میں `SanamAI` فولڈر Open کریں۔
4. Gradle Sync مکمل ہونے دیں (انٹرنیٹ درکار ہوگا)۔
5. Samsung A16 میں Developer options اور USB debugging فعال کرکے فون کو USB سے جوڑیں، یا Android Studio Emulator استعمال کریں۔
6. Run دبائیں۔

## اس Starter میں موجود کام
- اردو/رومن اردو بولنے کے لیے Android SpeechRecognizer
- فون کے Text-to-Speech سے جواب (آواز/زبان فون میں نصب TTS پر منحصر)
- YouTube، WhatsApp، Camera، Settings، Wi-Fi اور Bluetooth Settings کھولنے کے بنیادی کمانڈ
- دستیاب Camera flash کو آن/آف کرنے کی کوشش
- وقت بتانے کا کمانڈ
- بنیادی Text UI

## اہم حدود
- یہ ابھی Gemini Live API سے منسلک نہیں ہے۔ عام سوالات کے ذہین جواب کے لیے محفوظ Backend بنانا ہوگا۔
- Gemini API key کو APK یا Kotlin source میں ہرگز نہ رکھیں۔ اسے server environment secret میں رکھیں۔
- Speech recognition کے لیے فون میں Google Speech Services/مناسب recognition provider اور انٹرنیٹ درکار ہو سکتا ہے۔
- لڑکی جیسی آواز کی دستیابی فون کے TTS engine اور نصب voice packs پر منحصر ہے؛ ہر فون پر female Urdu voice لازمی نہیں۔
- Android بعض سیٹنگز براہ راست تبدیل نہیں کرنے دیتا؛ یہ ایپ متعلقہ Settings screen کھولتی ہے۔
- Background always-on listening، notifications access، calls/messages اور مکمل device control اس starter میں شامل نہیں۔ ان کے لیے الگ Android components، واضح اجازت اور حفاظتی confirmation درکار ہیں۔

## اگلا مرحلہ
Gemini Live API کو ایک authenticated backend کے ذریعے جوڑیں، پھر signed debug/release APK بنائیں اور حقیقی فون پر test کریں۔
