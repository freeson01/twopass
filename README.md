# TwoPass Plugin for Jenkins

![TwoPass](/docs/images/twopass_guide.png)

A two-factor authentication plugin for Jenkins. Supports Email OTP and Mobile OTP (TOTP) with individual user TwoPass management to enhance Jenkins access security.

[한국어 문서](/docs/README-KR.md)

## Introduction

The TwoPass Plugin adds a two-factor authentication security layer to Jenkins servers. Users must pass additional OTP (One-Time Password) authentication after the primary login to access Jenkins.

- **Email OTP**: 
  - **Free Edition**: Sends OTP to a unified email address (configured in Global Settings)
  - **Paid Edition**: Sends OTP to each user's registered Jenkins email address
- **Mobile OTP (TOTP)**: Mobile authentication using standard TOTP apps like Google Authenticator (Paid Edition only)
- **Per-User Controls**: Enable or disable TwoPass per account from the Per-User Management page
- **License-Gated Premium Features**: Mobile OTP, QR code enrollment, individual email delivery, etc. unlock based on license status
- **Admin-Friendly UI**: Configure everything under Jenkins Manage > Security > TwoPass Config
- **Session-Based Access**: No repeated OTP challenge while the same session remains active
- **License Expiration Warning**: Displays a warning banner 7 days before license expiration


## Prerequisites

- Jenkins 2.440.x or later
- **Email Extension Plugin** (required for Email OTP)
- E-mail Notification SMTP configuration (for Email OTP usage)
  - Configure in: Jenkins Manage > System > E-mail Notification
- **For Free Edition Email OTP**: Unified email address configuration required
- **For Paid Edition Email OTP**: Individual Jenkins account email registration required for each user


## Installation Guide
- Please refer to the [this guide](http://192.168.5.211:3100/) for installation and activation of the plugin.


## Troubleshooting

**Q1: Mobile OTP code keeps showing "Invalid"**
```
A: Check time synchronization between server and mobile device.
   Authentication may fail if time difference exceeds 5 minutes.
```

**Q2: Email OTP is not being sent**
```
A: Check the following:
   1. Email Extension Plugin is installed (required)
   2. SMTP server configuration in Jenkins Manage > System > E-mail Notification
   3. Free Edition: Verify that the unified email address is configured in Global Settings
   4. Paid Edition: Verify that the user has an email address registered in their account
      (Jenkins Manage > Users > [User ID] > Account > E-mail)
```

## Log Verification

* Manage Jenkins > Status Information > "**System Log**"
![logger01](/docs/images/logger/logger01.png)

* "**Add recoder**"
![logger02](/docs/images/logger/logger02.png)

* "**Recoder 생성**"
![logger03](/docs/images/logger/logger03.png)

* "**Logger 정보 입력**"
![logger04](/docs/images/logger/logger04.png)


## Contact US
- **Homepage**: [TwoPass](http://192.168.5.211:3100/)
- **Sales & Licensing**: sales@growin.co.kr
- **Phone**: 070-7101-3400
