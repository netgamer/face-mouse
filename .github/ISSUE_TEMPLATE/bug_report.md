---
name: Bug report
about: Something does not work — the cursor, the click, or the app
title: '[bug] '
labels: bug
assignees: ''
---

**What happened**
A clear description of the problem.

**What you expected**
What should have happened instead.

**Steps to reproduce**
1.
2.
3.

**Device and app**
- Phone model:
- Android version:
- Face Mouse version (Settings tab footer or APK name):

**Tracking numbers from the Test tab**
Open the **Test** tab and copy the tiles — this is usually what pins the problem down:
- Mouth ratio closed: `…` (e.g. 0.021)
- Mouth ratio when opening the mouth as wide as comfortable: `…`
- Threshold setting (Settings → mouth sensitivity): `…`
- Cursor angles shown while looking at the centre of the screen: `…`

**Settings**
- Cursor speed:
- Smoothing:
- Mirror X / Flip Y:
- Glasses, beard, mask, or low light? (affects ML Kit contours)

**Logs or screenshots**
If you can, attach `adb logcat -s FaceMouse` output or a screen recording. Please do not include personal content from other apps.
