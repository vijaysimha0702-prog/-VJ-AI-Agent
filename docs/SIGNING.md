# Installing and updating VJ Guide Local

The first two debug builds used the same Android application ID with different temporary certificates. Android refuses an update in that situation. A generic installation error can also have other causes.

The 64-bit personal variant uses com.vj.agent.guide.local and the launcher name **VJ Guide Local**. The com.vj.agent.guide beta can remain installed. Their data and notifications are separate. Existing reminders still belong to the app that scheduled them. Removing that app can delete them.

Beta 4 updates Guide Local beta 3 with the same identity. No uninstall is needed. Download the privately signed APK and open it from Downloads. Keep Play Protect and Samsung security protections enabled. Stop if the system shows a security warning. An installation failure happens before the app can record a diagnostic event.

## Build and sign

Keep the production keystore and password in the owner's private, backed-up signing environment. They must stay out of Git, logs, public workflow artifacts, and the APK. Future updates require the original key, the same application ID, and a non-decreasing version code.

1. GitHub tests the personal build layout using an ephemeral CI signer. Its signing-input artifact is a build intermediate. Do not install it. An installation with that signer cannot later accept a production key.
2. Download the signing inputs from the validated workflow on the expected commit. Check the archive digest, the APK hash and the hashes of each JAR against the workflow log. The signer uses Google's apksig library. Review the source and dependencies before giving the tool a private signing key.
3. In a trusted local environment with Java 21, sign the input with your original PKCS12 keystore and alias vj-local. Run the following command from the extracted directory. Enter the keystore password at the console. The output must be a new file.
4. Check the printed signing certificate fingerprint against the privately recorded identity and confirm the application contents match the tested input. The tool verifies the generated APK before reporting success. Keep a private backup of the key and a separate record of the password. Public certificates and fingerprints cannot restore lost private keys.

    java -cp 'lib/*' com.vj.signing.LocalSigner guide-input.apk VJ-Guide-Local.apk /private/path/vj-local.p12

Developers can also build with gradle :app:assembleGuidePersonal :signer:kit and sign the resulting unsigned personal APK offline. Only -PlocalTest enables ephemeral test signing. Emulator tests clear their test installation's vault. They are restricted to disposable emulators.
