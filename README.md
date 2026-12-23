# মানিকগঞ্জ সংবাদচিত্র Android App

আপনার Google Apps Script ওয়েবসাইটকে Android WebView অ্যাপ হিসেবে চালানোর প্রাথমিক GitHub-ready প্রজেক্ট।

## App details
- App name: মানিকগঞ্জ সংবাদচিত্র
- Package: `com.manikganj.sangbadchitra`
- Website: Google Apps Script URL in `MainActivity.kt`
- Minimum Android: 6.0 (API 23)
- Build: GitHub Actions

## GitHub থেকে APK তৈরি
1. এই ZIP ফাইলটি Extract করুন।
2. পুরো `Manikganj_Sangbadchitra_Android` ফোল্ডারের ভেতরের সব ফাইল একটি নতুন GitHub repository-তে Upload করুন।
3. GitHub repository খুলে **Actions** ট্যাবে যান।
4. `Build Android APK` workflow চালু/নির্বাচন করুন। প্রথমবার workflow দেখা না গেলে `main` branch-এ push করুন।
5. Build শেষ হলে workflow run-এর নিচে **Artifacts** থেকে `Manikganj-Sangbadchitra-debug-apk` ডাউনলোড করুন।
6. ZIP extract করলে `app-debug.apk` পাবেন।

## Android Studio দিয়ে build
Android Studio-তে ফোল্ডারটি Open করে Gradle Sync করুন, তারপর **Build > Build Bundle(s) / APK(s) > Build APK(s)**।

## গুরুত্বপূর্ণ
- Call লিংক `ACTION_DIAL` দিয়ে খোলে; সরাসরি কল করার permission চাওয়া হয় না।
- ফাইল নির্বাচন Android System Picker ব্যবহার করে; সাধারণ storage permission লাগে না।
- Download Manager ব্যবহার করে ফাইল Download হয়।
- বাইরের HTTP/HTTPS লিংক ডিফল্টভাবে বাইরের অ্যাপে খোলে। Google Apps Script-এর `script.google.com` ও `script.googleusercontent.com` অ্যাপের ভেতরে থাকে।
- Google Apps Script থেকে যদি অন্য কোনো প্রয়োজনীয় Google host-এ redirect হয়, সেটি `MainActivity.kt`-এর `internalHosts` তালিকায় যোগ করতে হতে পারে।
- এটি Debug APK তৈরি করে। Play Store বা production distribution-এর জন্য নিজের release keystore দিয়ে signed release build করতে হবে।
- Android 13+ notification permission বাধ্যতামূলকভাবে চাওয়া হয়নি; Download Manager-এর নিজস্ব notification behavior ডিভাইসভেদে ভিন্ন হতে পারে।
