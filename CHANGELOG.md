# EdEx Student Android v0.7.0

- Haptics rebuilt on the Vibrator API (works even when system touch feedback is off) + VIBRATE permission; toggle in Settings.
- Real floating glass bubbles (visible, faster drift); toggle in Settings; frozen during the exam.
- Settings screen replaces the Themes button: theme, haptic feedback, animated bubbles.
- Long texts (guide, questions, info cards, dialogs) are justified.
- Much bigger finish celebration (rings, two particle waves, confetti, bouncing check mark).
- Spacing, padding and hero size adapt to the screen size to avoid scrolling where possible.
- Confirmation dialogs blur the background (Android 12+; dimmed on older versions).
- Star hard questions ("نیاز به مرور"), ★ badge on the question dots, review list (starred + unanswered) in the finish dialog.

# EdEx Student Android v0.6.0 (premium effects)

- Haptic tick on buttons / option selection, spring press animation and touch shine on buttons.
- Timer: pulse in the last minute, milestone dots (30 / 10 min) on the ring, banner + haptic when crossing them.
- Numbered question dots (answered = filled) replace the progress bar; tap to jump to a question.
- Soft glass sheen on all glass surfaces; slowly drifting background bubbles (frozen during the exam).
- Splash logo animation at launch; sparkle burst + check mark after the answer file is saved.
- Shimmer skeleton while the exam file is being checked/opened.
- New true-black OLED theme with stronger accent glow on selected items.

# EdEx Student Android v0.5.1

- Removed the status text under the finish button while taking the exam.
- Removed the per-question score from the question header.
- Rewrote the Help screen (entering, taking, finishing the exam, rules).
- Paste disabled: paste removed from the text toolbar, large single insertions rejected in answer fields, clipboard cleared during the exam.
- Exam password type is detected from the file: only the national-ID field or the password field is enabled.
- Removed the file-name text under the exam-file picker button.

# EdEx Student Android v0.5.0

- Final submit button is a solid green call-to-action on the last question; save-answer button on the result screen is prominent too.
- «بازگشت به صفحه اصلی» appears after the answer file is saved.
- Animated transitions between screens and between questions (direction-aware slide + fade).
- About screen: centered frosted-glass card with the author credit.
- Glass confirmation dialogs.
- Donut timer with remaining time in the centre (accent -> orange after half -> red in the last minute).
- All digits displayed as Persian digits (typed digits are stored as Latin).
- Answer file name: «نام آزمون - پاسخنامه دانش آموز - نام دانش آموز - تاریخ و ساعت پایان (شمسی)».

# EdEx Student Android v0.4.0

- Default theme is now a glass (translucent, glowing) theme; 6 themes: blue, purple, green, gold, dark, light.
- New home screen (start exam, themes, help, about) and theme picker; choice is saved.
- Glass buttons, cards, option rows (selected option glows), timer chip.
- Edge-to-edge layout with system-bar and keyboard insets.
- Back on sub-screens returns home; Back on home/exam asks to exit.

# EdEx Student Android v0.3.0 (آزمون یار)

- App renamed to «آزمون یار».
- Full RTL layout: questions/answers right-aligned, radio/checkbox on the right of each option.
- Removed the raw question id from the question header (now «سؤال N»).
- Added ✕ exit button (top right) and a confirm-exit dialog on Back.
- Tapping anywhere on an option row selects it.
- Finish button moved to the bottom, separated from navigation, with a confirmation dialog.
- Removed the «آفلاین • Android Native» footer.
- Launcher icon rebuilt inside the adaptive-icon safe zone (no more cropping).

# EdEx Student Android v0.2.4

- Replaced `catch (_: Exception)` with named parameters for compatibility with Kotlin 2.0.21.
- Replaced ambiguous callable references (`a::put`, `random::nextBytes`) with explicit lambdas.
- ExamCrypto.kt verified: one import per line, MessageDigest/SecureRandom imported.

# EdEx Student Android v0.2.2

- Fixed malformed newline escape sequences in `ExamCrypto.kt` that prevented Kotlin compilation.
- Added the missing `MessageDigest` import on its own valid import line.
- Preserved nidV:3 PBKDF2-HMAC-SHA256 and AES-256-GCM handling.

# Changelog

## 0.2.0
- Added native exam-taking flow after student identity confirmation.
- Added all question types present in the EdEx Pro v0.4.2 student runner.
- Added per-student question/option randomization.
- Added countdown timer, navigation and automatic submission at timeout.
- Added encrypted Android Keystore session checkpoints and recovery.
- Added encrypted `.edex-response` export through Android document picker.
- Added expiry cleanup for local session data and an encrypted one-attempt tombstone.
- Fixed recovery of completed sessions and preserved the latest answers on timer auto-submit.
- Added GitHub Actions workflow for debug APK builds.
- Kept Ed25519 package signing explicitly pending; see SECURITY-ROADMAP.md.

## 0.1.0
- Initial native Android shell.
- Encrypted EdEx package reader and student identity matching.
- Screenshot deterrence via FLAG_SECURE.
