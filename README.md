# RaahSaathi AI

**Your Eyes-Free Companion. Your Path to Independence.**

RaahSaathi AI is a proposed Android-based navigation and environmental-awareness companion for blind and low-vision people. It aims to bring walking directions, voice interaction and camera-assisted scene awareness together in one accessible smartphone experience.

> **Project status:** This repository is being shared as the project concept and initial Android source-code repository for the iQOO Builders Cup idea submission. The features described below are the intended design and development scope; they should not be understood as proof that every feature is complete, field-tested or ready for independent navigation. No public APK or Play Store release is currently provided in this repository.

## The problem

Blind and low-vision pedestrians can face difficulties when navigating unfamiliar streets, crowded areas and public spaces. Turn-by-turn map directions can guide someone along a route, but they may not describe immediate surroundings or indicate that a footpath is obstructed. This can make everyday journeys more challenging, especially in busy urban environments.

## The proposed solution

RaahSaathi AI is designed to help users plan and follow walking routes using spoken instructions while optionally requesting information about their surroundings through the phone's rear camera.

The intended experience is:

1. The user speaks or enters a destination.
2. The app obtains the user's location and requests a pedestrian route.
3. The app presents the route on a map and provides spoken turn-by-turn guidance.
4. The user can open the rear-camera assistance feature and request an on-demand description of a camera frame.
5. The app can present the returned description through speech and optional vibration alerts.
6. Users can save destinations and record local reports about pedestrian obstacles.

The app is intended to **complement**, not replace, a white cane, guide dog, mobility training or established road-safety practices.

## Intended features

- **Accessible navigation:** A map-based walking route, current-location display, destination search and route guidance.
- **Rear-camera assistance:** A camera preview and user-initiated scene analysis, with separate camera-only and demonstration modes.
- **AI scene descriptions:** Gemini Vision integration is planned for explicit, on-demand image analysis. Camera footage is not intended to be continuously streamed to an AI service.
- **Voice interaction:** Spoken navigation and voice commands, initially planned for English and Hindi, with text input as a fallback.
- **Haptic feedback:** Vibration cues for selected navigation or caution events.
- **Community obstacle reports:** Local reports for issues such as blocked footpaths, construction, broken walkways and other pedestrian barriers.
- **Accessibility preferences:** Blind, low-vision and standard interface modes, with adjustable text, contrast and voice preferences.
- **Emergency shortcuts:** Optional user-configured emergency contact and consent-based location sharing.

## How the smartphone is used

RaahSaathi is designed around the capabilities of an Android smartphone:

| Phone capability | Intended use |
|---|---|
| GPS / location | Determine the user's position and follow a route |
| Rear camera | Show the environment and capture a frame when the user requests analysis |
| AI vision | Describe visible elements in a captured frame |
| Microphone | Receive spoken destination and app commands |
| Speaker / text-to-speech | Read directions and scene descriptions aloud |
| Vibration motor | Provide additional tactile cues |
| Local storage | Save settings, destinations and obstacle reports on the device |

## Proposed technology

The initial Android architecture is planned around:

- **Kotlin and Jetpack Compose** for the Android application and interface.
- **CameraX** for rear-camera preview and image capture.
- **Fused Location Provider** for device location.
- **OpenStreetMap** for map data, with appropriate attribution and usage-policy compliance.
- **Nominatim** for place search and geocoding, subject to its public-service usage policy.
- **OSRM** or another suitable routing service for pedestrian routes; pedestrian-profile availability must be verified for the chosen endpoint.
- **Android SpeechRecognizer and TextToSpeech** for voice input and spoken output.
- **VibrationEffect** for haptic feedback.
- **Room and DataStore** for local reports, saved places and preferences.
- **Firebase AI Logic / Gemini Vision** for consent-based, on-demand image analysis, subject to Firebase project configuration and model availability.

These are the proposed technologies and integration points. Actual availability and behaviour depend on implementation, configuration, device support and service limits.

## Privacy and safety principles

- Ask for camera, microphone and location permissions only when the related feature is used.
- Require clear user consent before sending a captured camera image for cloud AI analysis.
- Do not continuously upload or record camera footage by default.
- Do not expose API keys, service-account credentials or signing keys in the repository.
- Treat AI descriptions and community reports as fallible information, not verified safety data.
- Do not claim exact obstacle distances unless a separately validated depth-estimation capability is implemented.
- Do not tell a user that a road crossing is safe based only on camera or AI output.
- Always encourage use of established mobility aids and safe street-crossing practices.

**Safety notice:** RaahSaathi AI is an assistive-technology concept and is not a certified mobility aid. Camera-based scene analysis can miss objects, misclassify scenes or provide delayed or incomplete information. It must not replace a white cane, guide dog, mobility training, traffic awareness or the user's own judgement.

## Repository contents

The repository currently includes an Android project structure and configuration files, including:

- `app/` — Android application module.
- `gradle/` — Gradle wrapper configuration.
- `build.gradle.kts` and `settings.gradle.kts` — Gradle build configuration.
- `firebase.json`, `firebase-blueprint.json` and `firestore.rules` — Firebase-related project configuration and planning files.
- `.env.example` — Example environment configuration.

The precise implementation status of each feature should be checked in the source code and verified on a physical Android device before it is described as complete.

## Development and setup

This is an Android project, not a hosted web application. To inspect or build it locally:

1. Install a current compatible version of Android Studio and the Android SDK required by the project.
2. Clone or download this repository.
3. Open the repository root (the folder containing `settings.gradle.kts`) in Android Studio.
4. Allow Gradle sync to complete.
5. Review the project configuration and any required Firebase setup before running the app.
6. Build and test on an Android emulator, then validate camera, location, microphone, speech and vibration features on a physical Android phone.

Do not add private credentials, Firebase service-account files, signing keystores or passwords to Git. Use local, ignored configuration files or an appropriate secure configuration mechanism for any required secrets.

## Current status and next steps

This repository is intended to document the RaahSaathi AI concept and provide its initial Android project source. The next development and validation priorities are:

1. Verify the Android project builds from a clean checkout.
2. Validate onboarding, accessibility modes and local data storage.
3. Test GPS position, map display, place search and pedestrian routing.
4. Test simultaneous map display and rear-camera preview.
5. Integrate and validate consent-based Gemini image analysis.
6. Test English and Hindi speech input/output and haptic alerts.
7. Conduct usability and safety testing with blind and low-vision participants before making any real-world safety claims.

## iQOO Builders Cup

**Track:** Open Innovation  
**Project:** RaahSaathi AI  
**Focus:** Mobile-first accessible navigation and camera-assisted environmental awareness for blind and low-vision pedestrians.

For the idea-submission stage, this repository is provided as supporting project information and an initial source-code reference. It is not a claim of a completed, publicly released or safety-certified application.

## Acknowledgements

- OpenStreetMap contributors for map data, subject to OpenStreetMap's attribution and usage requirements.
- The Android, Kotlin, Jetpack Compose and CameraX ecosystems.
- Firebase and Gemini technologies, subject to their respective terms, configuration requirements and availability.
