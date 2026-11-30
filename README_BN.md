# খুশি — Android AI Companion (Starter v0.1.0)

এটি খুশি অ্যাপের প্রথম Android Native ভিত্তি। Kotlin + Jetpack Compose দিয়ে তৈরি।

## এখন যা আছে
- Dark violet UI এবং animated microphone
- ৫টি personality mood
- বাংলা SpeechRecognizer input
- Android TextToSpeech output
- Gemini text API এবং Groq chat API provider switch
- API key settings
- Local conversation history
- Local memory notes
- Microphone চাপলে চলমান TTS থামে (basic tap-to-interrupt)

## এখনো সম্পূর্ণ হয়নি
- Gemini Live bidirectional streaming audio / true barge-in
- নিরাপদ backend proxy
- background wake word
- AI-generated singing
- Play Store release signing

সাধারণ SpeechRecognizer + TextToSpeech ফোন কলের মতো continuous Live API নয়। পরবর্তী সংস্করণে Gemini Live streaming আলাদা করে যুক্ত করতে হবে।

## API Key
1. Gemini key: https://aistudio.google.com/app/apikey
2. Groq key: https://console.groq.com/keys
3. অ্যাপ খুলে Settings-এ গিয়ে নিজের key বসাও।

ফ্রি quota ও model availability provider-এর নীতির ওপর নির্ভরশীল। API Key APK-এর মধ্যে রাখা হলে দক্ষ ব্যবহারকারী সেটি বের করতে পারে। এই build ব্যক্তিগত পরীক্ষার জন্য; অন্যদের মধ্যে বিতরণের আগে backend proxy ব্যবহার করো।

## Android APK build (PC ছাড়াই GitHub Actions)
1. এই ZIP extract করে একটি GitHub repository-তে সব ফাইল upload করো।
2. repository-তে Actions চালু রাখো।
3. Actions → Build Khushi Android APK → Run workflow চাপো।
4. Build সফল হলে workflow run-এর Artifacts থেকে `Khushi-debug-apk` ডাউনলোড করো।
5. ZIP extract করে `app-debug.apk` Android ফোনে install করো।

## Package
`com.sqnayem.khushi`

## Version
`0.1.0` — Starter build. Build/test করার পরই পরবর্তী Live Voice phase যোগ করা উচিত।
