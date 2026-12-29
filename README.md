# Depression Test: PHQ-9 & GAD-7 (Android)

The Android app of [OnlineTherapy.me](https://onlinetherapy.me): self-report mental health questionnaires (PHQ-9, GAD-7,
ASRS v1.1, RAADS-14, PCL-5, PC-PTSD-5, ACE, Geriatric Depression Scale), scored on the phone by their publishers' rules,
with a history that never leaves the phone and a list of US online therapy services with their published prices.

It is not a medical device and does not diagnose, treat, cure, or prevent any medical condition. In the US, call or text
988 if you are thinking about suicide.

    cd android
    gradle testDebugUnitTest     # the scoring cases, and every screen drawn
    gradle assembleRelease

Every push builds the app and walks through it on several Android phones; the pictures are kept as a release.

The questionnaires belong to their owners and are reproduced under their terms, which the app names on each one.
Copyright 2026 O-mega Enterprise, Inc.
