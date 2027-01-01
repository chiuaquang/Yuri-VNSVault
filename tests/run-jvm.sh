#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_JAR:?}"; : "${ECJ_JAR:?}"; : "${JSON_JAR:?}"
mkdir -p build/test
python3 - "$ANDROID_JAR" build/android-stubs.jar <<'PY2'
import sys, zipfile
with zipfile.ZipFile(sys.argv[1]) as i, zipfile.ZipFile(sys.argv[2],'w',zipfile.ZIP_DEFLATED) as o:
 for n in i.namelist():
  if n.startswith('android/') and n.endswith('.class'): o.writestr(n,i.read(n))
PY2
java -jar "$ECJ_JAR" -source 17 -target 17 -encoding UTF-8 -nowarn -cp "$JSON_JAR:build/android-stubs.jar" -d build/test $(find tests/jvm shared/src/main/java -name '*.java') src/main/java/yuri/vnsvault/vn/{MlKitModelWorkflow,RtpImporter,RtpInnoExtractor,CabGameImport,BackgroundGameImport,EasyRpgTranslation,EasyRpgFileIndex,EasyRpgWebPolicy,EasyRpgNative,EasyRpgDiagnostics,EasyNativeBridge,OnsSessionRecord,OnsScript,OnsLiveTranslation,OnsStartup,AutoTranslationQueue,AutoTranslationRegistry,TranslationReservation,PortableTranslation,Game,GameFolders,GameCover,GameLanguageDetection,TranslationCore,ManualDictionary,WorkshopCache,RenpyRuntimeCapture,WorkshopPage,NativePatchOutput,NativePatchMetadata,NativeExportSnapshot,NativeExportAudit,OnsPatchWriter,TyranoPatchWriter,EasyRpgPatchWriter,EasyLcfSchema,EasyLcfNative,RgssAhead,RgssLivePoll,MvPatchWriter,MvLocaleBoot,MvL10nPack,MvNodeCompat,RgssPatchWriter,EssentialsMessages,RenpyLocalization,RenpyLanguageMenu,RenpyAutoExport,RenpyPackedScripts,RenpySourceFilter,MarshalScanner,Rijndael256,TesEnglish,FilesUtil,RuntimeManager,GodotNative,GodotPreviousLog,RenpyNative,LocalServer,Asar,AssistConfig,YuriFonts,TranslationLanguage,IndexTranslate,ProviderFailure,GoogleFree,BingWeb,OfflineModels,OfflineTranslator,ModelSettings,KeyPool,ProtectedTranslation,UntranslatedText,LiveAutoLanguage,LiveTranslationSession,WebGameDiagnostics,OfflineSave,DirectFolder,ImportProgress,ReleaseUpdate,ArchivePath,ArchivePasswordRequired,FastZipGameImport,ApkGameImport,ImportNames,SupportInfo,TranslationPrompt,AiModelCatalog,Metadata}.java mkxp-runtime/src/main/java/com/hatkid/mkxpz/TrainerValueScan.java mkxp-runtime/src/main/java/com/hatkid/mkxpz/analyzer/RgssArchive.java renpy-plugin/src/main/java/yuri/vnsvault/renpy/EnginePack.java renpy-plugin/src/main/java/yuri/vnsvault/renpy/NativeText.java renpy-plugin/src/main/java/yuri/vnsvault/renpy/NativeSavedText.java renpy-plugin/src/main/java/yuri/vnsvault/renpy/NativeRowRetry.java renpy-plugin/src/main/java/yuri/vnsvault/renpy/NativeTrainerBridge.java renpy-plugin/src/main/java/yuri/vnsvault/renpy/TrainerCatalog.java src/main/java/com/onscripter/{OnsAudioGate,OnsEglLifecycle}.java
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.CoreTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.GodotPckTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.GodotPck3Test
java -Xmx128m -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.GodotEmbeddedPckTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.GameLanguageDetectionTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.EasyRpgTranslationTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.TyranoPatchWriterTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.AllEngineExportTest "$PWD/build/test/ons-native-export"
java -jar "$ECJ_JAR" -source 17 -target 17 -encoding UTF-8 -nowarn -cp "build/test:$JSON_JAR:build/android-stubs.jar" -d build/test tests/MvLocaleBootTest.java
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.MvLocaleBootTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.MvL10nPackTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.MvNodeCompatTest
node tests/mv-node-compat-test.js
node tests/mv-custom-save-test.js
node tests/mv-optional-steam-test.js
node tests/mv-dynamic-text-test.js
node tests/mv-l10n-merge-test.js
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.EasyRpgPatchWriterTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.EasyRpgWebPolicyTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.NativePathTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.NativeSavePolicyTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.renpy.NativeEngineTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.shared.RenpyGameLoaderTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.shared.CubismCoreFileTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.shared.CubismSdkDiscoveryTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.GameCoverTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.renpy.NativeTextTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.shared.TranslationStorageTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.KeyPoolTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.RenpyLocalizationTest
PACKED_FIXTURE="$(mktemp -d)"
python3 tests/renpy-packed-fixture.py "$PACKED_FIXTURE"
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.RenpyPackedScriptsTest "$PACKED_FIXTURE"
python3 tests/renpy-portable-language-test.py "$PACKED_FIXTURE"
rm -rf "$PACKED_FIXTURE"


java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.SupportInfoTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.TranslationPromptTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.AiModelCatalogTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.ApkGameImportTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.MetadataTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.renpy.NativeTrainerBridgeTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.ImportNamesTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.renpy.TrainerCatalogTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.ManualTranslationTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.GameFoldersTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.AsarImportTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.PortableTranslationTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.AutoTranslationQueueTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.MlKitModelWorkflowTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.RtpImporterTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.RtpInnoExtractorTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.CabGameImportTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.GoogleFreeTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.BingWebTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.WorkshopCacheTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.TesEnglishTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.GameTextSafetyTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" com.hatkid.mkxpz.TrainerValueScanTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.RgssAheadTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.SavedTranslationLaunchTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.RenpySavedLaunchTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.RgssPatchWriterTest
java -jar "$ECJ_JAR" -source 17 -target 17 -encoding UTF-8 -nowarn -cp "build/test:$JSON_JAR:build/android-stubs.jar" -d build/test src/main/java/yuri/vnsvault/vn/{RgssSaveBackup,GameSaveExport,WolfSave,LibraryRemoval}.java tests/{RgssCustomSaveBackupTest,GameSaveExportTest,LibraryRemovalTest}.java
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.RgssCustomSaveBackupTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.GameSaveExportTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.LibraryRemovalTest
java -jar "$ECJ_JAR" -source 17 -target 17 -encoding UTF-8 -nowarn -cp "build/test:$JSON_JAR:build/android-stubs.jar" -d build/test src/main/java/yuri/vnsvault/vn/GameDeletion.java tests/GameDeletionTest.java
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.GameDeletionTest

java -jar "$ECJ_JAR" -source 17 -target 17 -d build/test mkxp-runtime/src/main/java/com/hatkid/mkxpz/FloatingMenuPosition.java tests/FloatingMenuPositionTest.java
java -cp build/test com.hatkid.mkxpz.FloatingMenuPositionTest

# Streamed raw imports and shared Web/SDL virtual control configuration.
java -jar "$ECJ_JAR" -source 17 -target 17 -encoding UTF-8 -nowarn -cp "build/test:$JSON_JAR:build/android-stubs.jar" -d build/test src/main/java/yuri/vnsvault/vn/TranslationImport.java tests/TranslationImportTest.java mkxp-runtime/src/main/java/com/hatkid/mkxpz/touch/{TouchLayout,TouchControl,WebKeySpec,HeldKeys,EditorHistory,EditorPanelGeometry}.java tests/VirtualControlsTest.java tests/TouchEditorTest.java tests/TouchLayoutUpgradeTest.java mkxp-runtime/src/main/java/com/hatkid/mkxpz/touch/KeyboardPages.java mkxp-runtime/src/main/java/cyou/joiplay/joipad/util/KeyboardUtils.java tests/JoiPadKeyboardTest.java
java -Xmx128m -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.TranslationImportTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" com.hatkid.mkxpz.touch.VirtualControlsTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" com.hatkid.mkxpz.touch.TouchEditorTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" com.hatkid.mkxpz.touch.TouchLayoutUpgradeTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" com.hatkid.mkxpz.touch.JoiPadKeyboardTest

java -jar "$ECJ_JAR" -source 17 -target 17 -d build/test mkxp-runtime/src/main/java/com/hatkid/mkxpz/touch/PointerGesture.java tests/PointerGestureTest.java
java -cp build/test com.hatkid.mkxpz.touch.PointerGestureTest

# Native tombstone reports and bounded startup recovery: no Android or game assets.
java -jar "$ECJ_JAR" -source 17 -target 17 -d build/test mkxp-runtime/src/main/java/com/hatkid/mkxpz/{NativeCrashTrace,RgssStartupRecovery}.java tests/RgssNativeStartupTest.java
java -cp build/test com.hatkid.mkxpz.RgssNativeStartupTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.LiveAutoLanguageTest

java -jar "$ECJ_JAR" -source 17 -target 17 -encoding UTF-8 -cp build/test -d build/test tests/FontFileTest.java
java -cp build/test FontFileTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.RgssLivePollTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.ReleaseUpdateTest

# Web controller/overlay DOM-key ownership and focus/pause cleanup.
java -jar "$ECJ_JAR" -source 17 -target 17 -encoding UTF-8 -cp build/test -d build/test src/main/java/yuri/vnsvault/vn/WebHeldKeys.java tests/WebHeldKeysTest.java
java -cp build/test yuri.vnsvault.vn.WebHeldKeysTest

java -cp "$JSON_JAR:build/android-stubs.jar:build/test" yuri.vnsvault.vn.BackgroundGameImportTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.TyranoLiveLaunchTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.WebGameDiagnosticsTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.WebSaveTransactionTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.OnsScriptTest "$PWD/build/test/ons-fixture.bin"
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.OnsLiveTranslationTest
bash tests/run-ons-saved.sh "$PWD/build/test/ons-fixture.bin" "$PWD/build/test/ons-native-export"
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" com.onscripter.OnsRuntimeLifecycleTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.OnsStartupTest

bash tests/run-easy-live-settings.sh "$ECJ_JAR" "$JSON_JAR"

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.shared.RenpySessionReportTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.EasyRpgDiagnosticsTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.OnsSessionRecordTest

# Single-pointer input, focus/pause release and renderer queue-wakeup regression.
java -jar "$ECJ_JAR" -source 17 -target 17 -encoding UTF-8 -cp build/test -d build/test src/main/java/com/onscripter/{OnsInputState,OnsEglLifecycle}.java tests/OnsTouchLifecycleTest.java
java -cp build/test com.onscripter.OnsTouchLifecycleTest
java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.YuriFreeLiveTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.IndexResumeTest

java -cp "build/test:$JSON_JAR:build/android-stubs.jar" yuri.vnsvault.vn.UntranslatedTextTest

# Godot explicit gettext editor (pure Java; no game files or runtime injection).
java -jar "$ECJ_JAR" -source 17 -target 17 -encoding UTF-8 -nowarn -cp build/test -d build/test src/main/java/yuri/vnsvault/vn/GodotPo.java tests/jvm/yuri/vnsvault/vn/GodotPoTest.java
java -cp build/test yuri.vnsvault.vn.GodotPoTest
