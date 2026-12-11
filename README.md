# Approov Tutorial: Android Kotlin OkHttp

This tutorial adds [Approov](https://approov.io) to a small Android app, one step at a time. The app, Shapes, is written in Kotlin and uses [OkHttp](https://square.github.io/okhttp/). It asks an API for a random shape.

You start with an API that trusts an API key built into the app. Anyone can copy that key. You finish with an API that only answers your genuine app, on a device that passed Approov's checks, with each request signed. It takes about 20 minutes.

To add Approov to your own app, use the [Approov package for OkHttp](https://github.com/approov/approov-service-okhttp). Its README covers setup for any app, and every option.

## Before you start

You need:

* An Approov account, trial or paid. Your account ID is in your onboarding email.
* The [Approov CLI](https://docs.approov.io/getting-started/cli-installation/), signed in to your account. Step 9 needs an admin role.
* [Android Studio](https://developer.android.com/studio) Meerkat 2024.3.1 or later. The project uses Android Gradle plugin 8.9.0, which needs it.
* An emulator or phone with Android 6.0 or later.
* This repo:

```sh
git clone https://github.com/approov/quickstart-android-kotlin-okhttp.git
```

Each line of app code you change is marked with a comment that names its step. To find the lines for step 5, search the project for `STEP 5`.

## Step 1: Run the Shapes app

Open the `shapes-app` folder in Android Studio with `File > Open`. Pick a device and run the app:

![Run App](readme-images/run-app.png)

You will see the Shapes app:

<p>
    <img src="readme-images/app-startup.png" width="256" title="Shapes App Startup">
</p>

The protection meter at the top shows which checks the API makes. It follows `shapes_url` in `shapes-app/app/src/main/res/values/strings.xml`, so it changes as you work through the tutorial.

Tap `Say hello`. The app calls `https://shapes.approov.io/hello` to check that it can reach the API:

<p>
    <img src="readme-images/hello-okay.png" width="256" title="Hello Okay">
</p>

Tap `Get shape`. The app calls `https://shapes.approov.io/v1/shapes/`, which checks only the `Api-Key` header:

<p>
    <img src="readme-images/shapes-good.png" width="256" title="Shapes Good">
</p>

**The API key is in the app, so anyone who unpacks the app or watches its traffic can copy the key and call the API.** The next steps fix that.

Every request also sends the header `X-Approov-Quickstart: quickstart-android-kotlin-okhttp`. The Shapes API uses it to count how many developers reach each step of this tutorial.

## Step 2: Add the Approov package

In `shapes-app/app/build.gradle`, add the package to the `dependencies` block, after `implementation libs.okhttp`:

```groovy
implementation("io.approov:service.okhttp:3.7.2")
```

Select `Sync Now` in the banner at the top of the file. The package brings in the Approov SDK. It needs OkHttp 5.3.2 and Kotlin 2.1 or later, which the app already uses.

## Step 3: Add the Shapes API to Approov

Tell Approov about the API domain:

```sh
approov api -add shapes.approov.io
```

The package adds an Approov token only to requests to domains you add here. Approov signs tokens for `shapes.approov.io` with a key that the Shapes API knows, so the API can check tokens from your account.

## Step 4: Register your signing certificate

Approov gives a valid token only to an app signed with a certificate you registered. Android Studio signs debug builds with the debug keystore on your computer. Register it:

```sh
approov appsigncert -add ~/.android/debug.keystore -storePassword android -autoReg -dev
```

On Windows, the keystore is in `%USERPROFILE%\.android\debug.keystore`.

`-dev` marks the certificate as a [development certificate](https://docs.approov.io/operations/app-signing-certificates/development-and-testing/). An app signed with it gets a valid token on an emulator and under the debugger. Use `-dev` only for development keystores, never for the certificate you release with.

If you registered this keystore before without `-dev`, the command fails. Run `approov appsigncert -list` to find its fingerprint, remove it with `approov appsigncert -remove <fingerprint>`, then add it again.

> **The change takes up to 30 seconds to reach the Approov cloud.** Carry on with steps 5 and 6 while you wait.

## Step 5: Initialize Approov

Open `ShapesApp.kt` in `shapes-app/app/src/main/java/io/approov/shapes/kotlin_okhttp`. Uncomment the two `STEP 5` lines:

```kotlin
import io.approov.service.okhttp.ApproovService
...
        ApproovService.initialize(applicationContext, "<your-approov-account-id>")
```

Replace `<your-approov-account-id>` with your account ID. It looks like `#123456#K/XPlLtfcwnWkzv99Wj5VmAxo4CrU267J1KlQyoz8Qo=`. If you don't have your onboarding email, this command prints it:

```sh
approov sdk -getConfigString
```

The account ID is not a secret. Android creates `ShapesApp` before any screen, so Approov is ready before the first request.

## Step 6: Send requests through Approov

Open `MainActivity.kt` in the same folder. Uncomment the `STEP 6` import. Then, in `getShape()`, comment out the plain client and uncomment the client from `ApproovService`:

```kotlin
        // *** STEP 6: COMMENT OUT THE LINE BELOW ***
        //val client = OkHttpClient()

        // *** STEP 6: UNCOMMENT THE LINE BELOW TO SEND REQUESTS THROUGH APPROOV ***
        val client = ApproovService.getOkHttpClient()
```

For each request to a domain you added in step 3, this client:

* fetches an Approov token and sends it in the `Approov-Token` header
* checks that the connection goes to the real API, using Approov's [Managed Trust Roots](https://docs.approov.io/security-configuration/dynamic-pinning/#managed-trust-roots), so a proxy cannot read or change the request

`Say hello` still uses a plain client, because `/hello` is not protected.

## Step 7: Check the Approov token

In `strings.xml`, change `shapes_url` to the v3 endpoint:

```xml
    <string name="shapes_url">https://shapes.approov.io/v3/shapes/</string>
```

The v3 endpoint checks the API key and the Approov token. Run the app and tap `Get shape`. You get a shape, and the meter fills the API key and Approov segments.

A valid token proves that the request came from your genuine app, on a device that passed Approov's checks. A copied API key is no longer enough to call the API. If you don't get a shape, see [If you don't get a shape](#if-you-dont-get-a-shape).

## Step 8: Sign each request

A token proves the app is genuine, but on its own it does not protect the request it travels with. Message signing adds a signature over the request, made with a key unique to this app install. The key is held in the Android Keystore.

1. In `ShapesApp.kt`, uncomment the `STEP 8` import and the `STEP 8` lines after `initialize`:

    ```kotlin
    import io.approov.service.okhttp.ApproovDefaultMessageSigning
    ...
            ApproovService.setServiceMutator(
                ApproovDefaultMessageSigning().setDefaultFactory(
                    ApproovDefaultMessageSigning.generateDefaultSignatureParametersFactory()
                )
            )
    ```

    The package now adds `Signature` and `Signature-Input` headers to each request that carries a token. This call must come after `initialize`, because `initialize` resets the configuration.

2. Put the install's public key in its Approov token, so the API can check the signature:

    ```sh
    approov policy -setInstallPubKey on
    ```

3. In `strings.xml`, change `shapes_url` to the v5 endpoint:

    ```xml
        <string name="shapes_url">https://shapes.approov.io/v5/shapes/</string>
    ```

4. Run the app and tap `Get shape`. You get a shape, and the meter fills all three segments: API key, Approov and Signature.

The v5 endpoint checks the install signature. It fills the Signature segment only when the API says the signature was valid. If message signing is off for your account, you still get a shape, and the meter says the requests are not signed.

The package can also add an account signature. The v5 endpoint accepts it but does not check it, because the Shapes API is shared by every Approov account and cannot know your account's key. See [message signing](https://github.com/approov/approov-service-okhttp/blob/main/ADVANCED.md#message-signing) in the package docs.

## Step 9: Protect the API key without changing the API

Sometimes you cannot add a token check to the API, for example when a third party runs it. Approov can still keep the API key out of your app. The app sends a placeholder, and the package swaps in the real key just before the request leaves, only on a device that passed Approov's checks.

1. In `strings.xml`, change `shapes_url` back to the v1 endpoint, which checks only the API key. Replace the API key with a placeholder:

    ```xml
        <string name="shapes_url">https://shapes.approov.io/v1/shapes/</string>
        ...
        <string name="shapes_api_key">shapes_api_key_placeholder</string>
    ```

2. Store the real key in Approov as a [secure string](https://docs.approov.io/backend-integration/secure-strings/). This needs an admin role:

    ```sh
    approov secstrings -addKey shapes_api_key_placeholder -predefinedValue yXClypapWNHIifHUWmBIyPFAm
    ```

3. In `ShapesApp.kt`, uncomment the `STEP 9` line:

    ```kotlin
            ApproovService.addSubstitutionHeader("Api-Key", null)
    ```

    This tells the package that the value of the `Api-Key` header is the name of a secure string.

4. Run the app and tap `Get shape`. You get a shape, though the app no longer contains the API key.

You can use both approaches in one app: tokens for the APIs you run, secure strings for the ones you don't.

## If you don't get a shape

The card under the shape says why the request failed and what to check. Tap the copy button to copy the request ID. The app also writes each result to logcat under the `Shapes` tag, for example `Shapes GET /v3/shapes 400 token_missing <request ID>`. Include that line if you contact Approov support.

<p>
    <img src="readme-images/shapes-token-missing.png" width="256" title="Shapes Token Missing">
</p>

| The card shows | What it means | What to check |
|---|---|---|
| `token_missing` | The request had no Approov token. | Step 6 is done, and `approov api -list` shows `shapes.approov.io`. |
| `token_signature_invalid` | The device did not pass Approov's checks, so it got a token the API rejects. | Step 4, and that 30 seconds have passed since. Then the steps below. |
| `api_key_invalid` | The API key is wrong. In step 9, the secure string was not substituted. | The `secstrings` command and the `STEP 9` line in step 9. |
| Not sent, with an ARC | Approov stopped the request before it was sent. | Send the ARC to Approov support, or [decode it](https://docs.approov.io/app-integration/frontend/attestation/#decoding-an-attestation-response-code). |
| Not sent, pinning check | A proxy such as Charles or mitmproxy is intercepting traffic. | Turn the proxy off. |

To see why a device failed:

* Turn on the package's debug log, then look in logcat for the token line and its `arc` value:

    ```sh
    adb shell setprop log.tag.ApproovService DEBUG
    ```

    See [diagnostics](https://github.com/approov/approov-service-okhttp/blob/main/ADVANCED.md#diagnostics) in the package docs.

* Open your account's [metrics](https://docs.approov.io/operations/metrics-graphs/grafana-overview/) with `approov metrics`. Results show up within a minute or so.
* If your device fails your account's security policy, for example because it is rooted, force it to pass. This applies to the device that fetched a token most recently:

    ```sh
    approov forcepass -addDevice latest
    ```

## Add Approov to your own app

The Shapes API did the server side of this tutorial for you. For your own app:

1. Add the package to your app with the [Approov package for OkHttp](https://github.com/approov/approov-service-okhttp) README.
2. [Check Approov tokens on your backend](https://docs.approov.io/getting-started/integrate-backend/), and signatures if you sign requests. Until your backend checks the token, your API is not protected.
3. [Register your release signing certificate](https://docs.approov.io/getting-started/add-app-signing-certificates/).
4. [Go live](https://docs.approov.io/getting-started/go-live/). Monitor first, then reject requests without a valid token.
