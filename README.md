# ShiftPay — Shift Pay Tracker

A modern, dark-first Android finance app for shift workers (warehouse, factory, delivery, hospitality) built with Kotlin & Jetpack Compose.

## Features
- **Slide to Clock In / Clock Out** with haptic feedback & **real-time live earnings ticker**
- **Break & Holiday controls** during live shifts, persisted locally across app restarts
- **Fast Manual Shift Entry** with 1-tap shift presets (Morning / Day / Late / Night) and live pay preview
- **Accurate Pay Engine**: base hourly rate, daily & weekly overtime multipliers, night shift windows crossing midnight, weekend & holiday premiums, unpaid breaks, and multiple jobs
- **Dashboard**: This Week / This Month toggle, Apple Fitness-style weekly goal ring, workday logging streak, and interactive 7-day bar chart
- **Calendar & History**: monthly shift calendar with color-coded indicators, edit/delete with Undo
- **Payslip Audit**: compare expected gross/estimated net pay against what your employer paid and immediately spot underpayments
- **Exports**: free CSV export + printable PDF pay summary report (24h unlock via Rewarded Ad)
- **Localization**: English, Portuguese, and French
- **Privacy & Ads**: 100% offline local storage; Google UMP (GDPR/EU) consent + AdMob (debug builds use test ads; release builds use live ads)

## AdMob configuration
Debug builds use Google's test ad units and test App ID. Release builds use the production IDs configured in `app/src/main/java/com/frostcoregames/shiftpay/ads/AdConfig.kt` and the release `admobAppId` manifest placeholder in `app/build.gradle.kts`.

## Privacy policy
https://micky9889900.github.io/shiftpay/privacy.html
