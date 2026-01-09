# TwoPass Plugin for Jenkins

![TwoPass](/docs/images/twopass_guide.png)

Jenkins용 2단계 인증 플러그인입니다. 이메일 OTP와 모바일 OTP(TOTP)를 지원하며, 사용자별 개별 TwoPass 설정을 통해 Jenkins 접근 보안을 강화합니다.

[English Documentation](/README.md)

## 소개

TwoPass 플러그인은 Jenkins 서버에 이중 인증 보안 레이어를 추가합니다. 사용자는 기본 로그인 후 추가로 OTP(One-Time Password) 인증을 통과해야 Jenkins에 접근할 수 있습니다.

- **이메일 OTP**: 
  - **무료 버전**: 통합 이메일 주소로 모든 사용자의 OTP 발송 (Global Settings에서 설정)
  - **유료 버전**: 각 사용자의 계정 이메일 주소로 OTP 발송
- **모바일 OTP (TOTP)**: Google Authenticator 등 표준 TOTP 앱을 사용한 모바일 인증 (유료 버전 전용)
- **사용자별 관리**: Per-User Management 화면에서 계정별 TwoPass Enable/Disable 제어
- **라이선스 기반 프리미엄 기능**: 라이선스 상태에 따라 모바일 OTP, QR 코드, 개별 이메일 발송 등 고급 기능 제공
- **관리자 친화적 UI**: Jenkins 관리 > Security > TwoPass Config에서 직관적으로 설정
- **세션 기반 인증 유지**: 2차 인증 완료 후 동일 세션에서는 재인증 불필요
- **라이선스 만료 경고**: 라이선스 만료 7일 전부터 경고 배너 표시


## 필수 조건

- Jenkins 2.440.x 이상
- **Email Extension Plugin** (이메일 OTP 사용시 필수)
- E-mail Notification SMTP 설정 (이메일 OTP 사용시)
  - 설정 위치: Jenkins 관리 > System > E-mail Notification
- **무료 버전 이메일 OTP**: 통합 이메일 주소 설정 필요
- **유료 버전 이메일 OTP**: 사용자별 Jenkins 계정 이메일 등록 필요


## 설치 가이드
- 플러그인 설치 및 활성화 방법은 [가이드](http://192.168.5.211:3100/)를 참고하세요.


## 문제 해결

**Q1: 모바일 OTP 코드가 계속 "잘못되었습니다"라고 나타납니다**
```
A: 서버와 모바일 기기의 시간 동기화를 확인하세요. 
   시간 차이가 5분 이상 나면 인증이 실패할 수 있습니다.
```

**Q2: 이메일 OTP가 발송되지 않습니다**
```
A: 다음 사항을 확인하세요:
   1. Email Extension Plugin이 설치되어 있는지 확인 (필수)
   2. Jenkins 관리 > System > E-mail Notification에서 SMTP 서버 설정 확인
   3. 무료 버전: Global Settings에서 통합 이메일 주소가 설정되어 있는지 확인
   4. 유료 버전: 해당 사용자의 계정에 이메일 주소가 등록되어 있는지 확인
      (Jenkins 관리 > 사용자 > [User ID] > Account > E-mail)
```

## 디버그 로그 활성화

- Jenkins 관리 > Status Information > "**System Log**"
![logger01](/docs/images/logger/logger01.png)

- "**Add recoder**"
![logger02](/docs/images/logger/logger02.png)

- "**Recoder 생성**"
![logger03](/docs/images/logger/logger03.png)

- "**Logger 정보 입력**"
![logger04](/docs/images/logger/logger04.png)


## Contact US

- **홈페이지**: [TwoPass](http://192.168.5.211:3100/)
- **문의**: sales@growin.co.kr
- **전화**: 070-7101-3400
