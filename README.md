# Approov Tutorial: Android Java gRPC

**This tutorial is for Android apps written in Java that use [gRPC-Java](https://github.com/grpc/grpc-java) for their API calls.** It adds Approov to a sample app with the [Approov gRPC package](https://github.com/approov/approov-service-android-java-grpc). Using another language or networking library? See the [other quickstarts](https://approov.io/resource/quickstarts/).

The sample app, Shapes, asks an API for a random shape. Right now, anyone who copies the app's API key gets a shape too. **After this tutorial, only your app does.**

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="readme-images/how-it-works-dark.svg">
  <img alt="Now the Shapes app and anyone with a copied API key both get a shape. After this tutorial the app proves to the Approov cloud that it is genuine, gets a token and sends it with each call, so a copied key is rejected." src="readme-images/how-it-works-light.svg">
</picture>

## How the gRPC package works

You don't rewrite your gRPC code. You build the channel with `ApproovChannelBuilder` in place of `ManagedChannelBuilder`, and add an `ApproovClientInterceptor` to the stub. The interceptor adds what Approov needs to each call. In this tutorial that is step 6.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="readme-images/package-dark.svg">
  <img alt="Your code makes gRPC calls as before, through a stub on a channel from ApproovChannelBuilder, with an ApproovClientInterceptor added. The interceptor adds the Approov token, fills in secure strings, and signs the call if you turn it on. The channel checks the connection goes to the real API. Both use the Approov SDK, which talks to the Approov cloud." src="readme-images/package-light.svg">
</picture>

To add Approov to your own app later, follow the [package README](https://github.com/approov/approov-service-android-java-grpc).

## What you will do

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="readme-images/journey-dark.svg">
  <img alt="What the API checks as you go: API key only at step 1, an Approov token from step 7, and at step 8 the API key is delivered at runtime as a secure string." src="readme-images/journey-light.svg">
</picture>

Eight steps, about 20 minutes. Each line of code you change is marked with a `STEP` comment and its number.

## Before you start

* An Approov account. Your **config string** is in your onboarding email.
* The [Approov CLI](https://docs.approov.io/getting-started/cli-installation/), signed in. Step 8 needs an admin role.
* [Android Studio](https://developer.android.com/studio) Meerkat 2024.3.1 or later.
* An emulator or phone with Android 6.0 or later.
* This repo:

    ```sh
    git clone https://github.com/approov/quickstart-android-java-grpc.git
    ```

## Run it

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="readme-images/step-1-dark.svg">
  <img alt="Step 1 of 8, run it. Changes: run the app." src="readme-images/step-1-light.svg">
</picture>

### Run the app

Open the `shapes-app` folder in Android Studio and run the app. Tap **Get shape**.

<img src="readme-images/shapes-good.png" width="240" alt="The Shapes app showing a yellow circle, with the gRPC status OK">

The app calls the `Shape` method of the Shapes gRPC service at `grpc.shapes.approov.io`. Right now the service checks only an API key, and the key is inside the app. **Anyone who copies the key gets a shape too.**

<details>
<summary>What else is on the screen</summary>

* **Say hello** calls the `Hello` method, which checks nothing, to show that the app can reach `grpc.shapes.approov.io`.
* When a call fails, the card under the shape shows the gRPC status, says why and what to check.
* Each result is also logged under the `Shapes` tag, for example `Shapes gRPC /shapes.Shape/ApproovShape UNKNOWN - -`. Include that line if you contact Approov support.
* Each call sends the `x-approov-quickstart: quickstart-android-java-grpc` metadata, so the Shapes service can tell which quickstart called it.
</details>

## Set up Approov

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="readme-images/part-setup-dark.svg">
  <img alt="You change build.gradle, ShapesApp.java and MainActivity.java, and run approov api -add and approov appsigncert -add in the terminal, so the Approov cloud knows your API and your app." src="readme-images/part-setup-light.svg">
</picture>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="readme-images/step-2-dark.svg">
  <img alt="Step 2 of 8, set up Approov. Changes: build.gradle." src="readme-images/step-2-light.svg">
</picture>

### Add the package

In `shapes-app/app/build.gradle`, uncomment the two `STEP 2` lines, then select **Sync Now**:

```groovy
    implementation("io.approov:service.grpc:3.5.4")
    implementation("io.approov:approov-android-sdk:3.7.0")
```

The second line selects the latest Approov SDK. Without it, Gradle uses SDK 3.5.3, the version the package names.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="readme-images/step-3-dark.svg">
  <img alt="Step 3 of 8, set up Approov. Changes: terminal." src="readme-images/step-3-light.svg">
</picture>

### Tell Approov about the API

```sh
approov api -add grpc.shapes.approov.io
```

<details>
<summary>Why</summary>

The package adds an Approov token only to calls to domains you add here. Approov signs tokens for `grpc.shapes.approov.io` with a key the Shapes service knows, so the service can check them.
</details>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="readme-images/step-4-dark.svg">
  <img alt="Step 4 of 8, set up Approov. Changes: terminal." src="readme-images/step-4-light.svg">
</picture>

### Register your debug certificate

```sh
approov appsigncert -add ~/.android/debug.keystore -storePassword android -autoReg -dev
```

On Windows the keystore is `%USERPROFILE%\.android\debug.keystore`. **The change takes up to 30 seconds to arrive**, so carry on with steps 5 and 6.

<details>
<summary>Why, and what if it fails</summary>

Approov gives a valid token only to an app signed with a certificate you registered. Android Studio signs debug builds with this keystore. `-dev` marks it as a [development certificate](https://docs.approov.io/operations/app-signing-certificates/development-and-testing/), so the app also passes on an emulator and under the debugger. Never use `-dev` for your release certificate.

If this keystore is already registered without `-dev`, the command fails. Find its fingerprint with `approov appsigncert -list`, remove it with `approov appsigncert -remove <fingerprint>`, and add it again.
</details>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="readme-images/step-5-dark.svg">
  <img alt="Step 5 of 8, set up Approov. Changes: ShapesApp.java." src="readme-images/step-5-light.svg">
</picture>

### Start Approov when the app starts

In `ShapesApp.java`, uncomment the two `STEP 5` lines. Replace `<enter-your-config-string-here>` with your config string:

```java
import io.approov.service.grpc.ApproovService;
...
        ApproovService.initialize(getApplicationContext(), "<enter-your-config-string-here>");
```

The config string tells the Approov SDK which account your app belongs to, and holds that account's public key. It looks like `#123456#K/XPlLtfcwnWkzv99Wj5VmAxo4CrU267J1KlQyoz8Qo=`. It is not a secret. If you can't find it, run `approov sdk -getConfigString`.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="readme-images/step-6-dark.svg">
  <img alt="Step 6 of 8, set up Approov. Changes: MainActivity.java." src="readme-images/step-6-light.svg">
</picture>

### Send calls through Approov

In `MainActivity.java`, uncomment the two `STEP 6` imports. Then swap the two `STEP 6` channel lines in `openChannel()`:

```java
        // ManagedChannel channel = ManagedChannelBuilder.forAddress(host, port).build();
        ManagedChannel channel = ApproovChannelBuilder.forAddress(host, port).build();
```

And swap the `STEP 6` interceptor lines in `getShape()`:

```java
            // stub = stub.withInterceptors(apiKeyAddingClientInterceptor);
            stub = stub.withInterceptors(new ApproovClientInterceptor(channel),
                    apiKeyAddingClientInterceptor);
```

<details>
<summary>What the channel and the interceptor do</summary>

For each call to a domain you added in step 3:

* the interceptor fetches an Approov token and sends it in the `Approov-Token` metadata
* the channel checks that the connection goes to the real API, using Approov's [Managed Trust Roots](https://docs.approov.io/security-configuration/dynamic-pinning/#managed-trust-roots), so a proxy can't read or change the call

Keep the Approov interceptor first in the list. gRPC starts the last interceptor in the list first, so the API key is already in the metadata when the Approov interceptor runs. Step 8 needs that.

**Say hello** uses the same channel but no Approov interceptor, because `Hello` is not protected.
</details>

## Prove it's your app

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="readme-images/part-token-dark.svg">
  <img alt="The app proves to the Approov cloud that it is genuine and gets a token. Its ApproovShape call carries the API key and the Approov token, and the Shapes API checks both." src="readme-images/part-token-light.svg">
</picture>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="readme-images/step-7-dark.svg">
  <img alt="Step 7 of 8, prove it's your app. Changes: MainActivity.java, run the app." src="readme-images/step-7-light.svg">
</picture>

### Check the Approov token

In `MainActivity.java`, swap the two `STEP 7` lines in `getShape()`, so the app calls `ApproovShape` in place of `Shape`:

```java
            // ShapeReply response = stub.shape(ShapeRequest.newBuilder().build());
            ShapeReply response = stub.approovShape(ApproovShapeRequest.newBuilder().build());
```

Run the app and tap **Get shape**. You should get a shape, and the log line names the new method: `Shapes gRPC /shapes.Shape/ApproovShape OK - -`.

**A copied key is no longer enough.** `ApproovShape` also needs a valid Approov token, and only your app, on a device that passed Approov's checks, gets one. No shape? See [If you don't get a shape](#if-you-dont-get-a-shape).

<details>
<summary>Why there is no signing step</summary>

The Shapes gRPC service checks the API key and the Approov token. It does not check request signatures, so this tutorial does not sign calls.
</details>

## Runtime Secrets

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="readme-images/part-secret-dark.svg">
  <img alt="Your code sends a placeholder. The Approov package swaps in the real key, which the Approov cloud delivers at runtime as a secure string only to a genuine app, and the Shapes API gets the real key." src="readme-images/part-secret-light.svg">
</picture>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="readme-images/step-8-dark.svg">
  <img alt="Step 8 of 8, Runtime Secrets. Changes: MainActivity.java, terminal, ShapesApp.java, run the app." src="readme-images/step-8-light.svg">
</picture>

### Deliver the API key at runtime

Use this when you can't change the API, for example when a third party runs it. With Approov Runtime Secrets, the key no longer ships in your app. Approov stores it as a **secure string** and delivers it at runtime, only to your genuine app.

1. In `MainActivity.java`, swap the two `STEP 7` lines back, as their `STEP 8` notes say, so the app calls `Shape` again. Then replace the API key with a placeholder:

    ```java
    private String apiSecretKey = "shapes_api_key_placeholder";
    ```

2. Store the real key in Approov as a secure string:

    ```sh
    approov secstrings -addKey shapes_api_key_placeholder -predefinedValue yXClypapWNHIifHUWmBIyPFAm
    ```

3. In `ShapesApp.java`, uncomment the `STEP 8` line.

Run the app and tap **Get shape**. You get a shape, **but the key is no longer in the app.** The app sends the placeholder, and the package swaps in the secure string just before the call leaves, only on a device that passed Approov's checks.

<details>
<summary>More about secure strings</summary>

The `STEP 8` line tells the package that the `Api-Key` metadata holds the name of a [secure string](https://docs.approov.io/backend-integration/secure-strings/). You can use both approaches in one app: tokens for the APIs you run, secure strings for the ones you don't.
</details>

## If you don't get a shape

The card under the shape says what went wrong.

<img src="readme-images/shapes-unauthorized.png" width="240" alt="The Shapes app showing an UNKNOWN Unauthorized rejection with a hint">

The Shapes service answers a wrong API key and a missing or invalid Approov token in the same way: `UNKNOWN`, with "Unauthorized". The step you just did tells you where to look.

| The card shows | Check |
|---|---|
| `UNKNOWN`, Unauthorized, after step 7 | Step 6 is done, and `approov api -list` shows `grpc.shapes.approov.io` (step 3). If so, the device failed Approov's checks: check step 4, and wait 30 seconds after it. |
| `UNKNOWN`, Unauthorized, after step 8 | The `secstrings` command, the placeholder and the `STEP 8` line. |
| Not sent, with an ARC | Approov stopped the call. Send the ARC to support, or [decode it](https://docs.approov.io/app-integration/frontend/attestation/#decoding-an-attestation-response-code). |
| Not sent, pinning check | A proxy such as Charles or mitmproxy is intercepting traffic. Turn it off. |

<details>
<summary>Still stuck</summary>

* See why a device failed: the package logs the result of each token fetch under the `ApproovService` tag. Look in logcat for the `Token for grpc.shapes.approov.io` line and its `arc` value. `{"status":"UNKNOWN_URL"}` means step 3 is missing.

    ```sh
    adb logcat -s ApproovService
    ```

* See your account's results with `approov metrics`. They show up within a minute.
* If your device fails your security policy, for example because it is rooted, force the device that fetched a token most recently to pass:

    ```sh
    approov forcepass -addDevice latest
    ```
</details>

## Next: your own app

The Shapes service did the server side for you. For your own app:

1. Add Approov with the [package README](https://github.com/approov/approov-service-android-java-grpc).
2. [Check Approov tokens on your backend](https://docs.approov.io/getting-started/integrate-backend/). Until your backend checks them, your API is not protected.
3. [Register your release signing certificate](https://docs.approov.io/getting-started/add-app-signing-certificates/).
4. [Go live](https://docs.approov.io/getting-started/go-live/): monitor first, then reject calls without a valid token.
