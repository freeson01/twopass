package io.jenkins.plugins.twopass.services;

import com.warrenstrange.googleauth.GoogleAuthenticator;

import com.warrenstrange.googleauth.GoogleAuthenticatorConfig;

import io.jenkins.plugins.twopass.TwoPassAuthGlobalConfiguration;
import jenkins.model.Jenkins;
import org.apache.commons.codec.binary.Base32;

import java.security.SecureRandom;
import java.util.concurrent.TimeUnit;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * OTP 생성 및 검증을 담당하는 서비스 클래스
 */
public class OTPService {
    
    private static final int OTP_LENGTH = 6;
    private static final int EMAIL_OTP_VALIDITY_MINUTES = 5;
    private static final int MOBILE_OTP_WINDOW = 10;
    
    private static OTPService instance;
    private final GoogleAuthenticator authenticator;
    private final SecureRandom random;
    
    private final Map<String, EmailOTP> emailOtpStore = new ConcurrentHashMap<>();
    
    private OTPService() {
        this.random = new SecureRandom();
        
        // Google Authenticator 설정
        GoogleAuthenticatorConfig config = new GoogleAuthenticatorConfig.GoogleAuthenticatorConfigBuilder()
            .setTimeStepSizeInMillis(TimeUnit.SECONDS.toMillis(30))
            .setWindowSize(MOBILE_OTP_WINDOW)
            .setCodeDigits(OTP_LENGTH)
            .build();
            
        this.authenticator = new GoogleAuthenticator(config);
        
        // 설정 정보 로그 출력
        // java.util.logging.Logger logger = java.util.logging.Logger.getLogger(OTPService.class.getName());
        // logger.info("=== GoogleAuthenticator Initialized ===");
        // logger.info("Time Step: 30 seconds");
        // logger.info("Window Size: " + MOBILE_OTP_WINDOW + " (±" + (MOBILE_OTP_WINDOW * 30) + " seconds)");
        // logger.info("Code Digits: " + OTP_LENGTH);
    }
    
    public static synchronized OTPService getInstance() {
        if (instance == null) {
            instance = new OTPService();
        }
        return instance;
    }
    
    public String generateEmailOTP(String username) {
        String otp = String.format("%06d", random.nextInt(1000000));
        long expirationTime = System.currentTimeMillis() + 
            TimeUnit.MINUTES.toMillis(EMAIL_OTP_VALIDITY_MINUTES);
        
        emailOtpStore.put(username, new EmailOTP(otp, expirationTime));
        
        return otp;
    }
    
    public boolean verifyEmailOTP(String username, String inputOtp) {
        EmailOTP storedOtp = emailOtpStore.get(username);
        
        if (storedOtp == null) {
            return false;
        }
        
        if (System.currentTimeMillis() > storedOtp.expirationTime) {
            emailOtpStore.remove(username);
            return false;
        }
        
        boolean valid = storedOtp.otp.equals(inputOtp);
        
        if (valid) {
            emailOtpStore.remove(username);
        }
        
        return valid;
    }
    
    public String generateMobileSecret(String username) {
        java.util.logging.Logger logger = java.util.logging.Logger.getLogger(OTPService.class.getName());
        
        // 라이선스 검증: Mobile OTP는 유료 라이선스 필요
        TwoPassAuthGlobalConfiguration config = TwoPassAuthGlobalConfiguration.get();
        if (!config.isPremiumFeaturesEnabled()) {
            logger.warning("Mobile Secret 생성 시도되었지만 유료 라이선스가 없음: " + username);
            return null;
        }
        
        // logger.info("=== Mobile Secret Generation Start ===");
        // logger.info("Username: " + username);
        
        byte[] secretBytes = new byte[20];
        random.nextBytes(secretBytes);
        
        Base32 base32 = new Base32();
        String secret = base32.encodeAsString(secretBytes);
        
        // logger.info("생성된 시크릿 길이: " + secret.length());
        // logger.info("시크릿 시작 부분: " + secret.substring(0, Math.min(8, secret.length())) + "...");
        
        config.setUserMobileSecret(username, secret);
        // logger.info("시크릿이 영구 저장됨 for user: " + username);
        
        return secret;
    }
    
    /**
     * Mobile Secret을 임시로 생성합니다 (영구 저장하지 않음).
     * QR 코드 등록 화면에서 사용되며, OTP 검증 성공 시에만 영구 저장됩니다.
     */
    public String generateMobileSecretTemporary(String username) {
        java.util.logging.Logger logger = java.util.logging.Logger.getLogger(OTPService.class.getName());
        
        // 라이선스 검증: Mobile OTP는 유료 라이선스 필요
        TwoPassAuthGlobalConfiguration config = TwoPassAuthGlobalConfiguration.get();
        if (!config.isPremiumFeaturesEnabled()) {
            logger.warning("Mobile Secret 생성 시도되었지만 유료 라이선스가 없음: " + username);
            return null;
        }
        
        // logger.info("=== Mobile Secret 임시 생성 (영구 저장 안 함) ===");
        
        byte[] secretBytes = new byte[20];
        random.nextBytes(secretBytes);
        
        Base32 base32 = new Base32();
        String secret = base32.encodeAsString(secretBytes);
        
        // 영구 저장하지 않고 secret만 반환
        return secret;
    }
    
    public String getMobileSecret(String username) {
        TwoPassAuthGlobalConfiguration config = TwoPassAuthGlobalConfiguration.get();
        return config.getUserMobileSecret(username);
    }
    
    public boolean verifyMobileOTP(String username, String inputOtp) {
        java.util.logging.Logger logger = java.util.logging.Logger.getLogger(OTPService.class.getName());
        
        // 라이선스 검증: Mobile OTP는 유료 라이선스 필요
        TwoPassAuthGlobalConfiguration config = TwoPassAuthGlobalConfiguration.get();
        if (!config.isPremiumFeaturesEnabled()) {
            logger.warning("Mobile OTP 검증 시도되었지만 유료 라이선스가 없음: " + username);
            return false;
        }
        
        // logger.info("=== 모바일 OTP 검증 시작 ===");
        // logger.info("Username: " + username);
        // logger.info("Input OTP: " + inputOtp);
        
        String secret = config.getUserMobileSecret(username);
        
        if (secret == null) {
            logger.warning("Secret이 존재하지 않음 for user: " + username);
            return false;
        }
        
        return verifyMobileOTPWithSecret(username, inputOtp, secret);
    }
    
    /**
     * 특정 secret으로 Mobile OTP를 검증합니다.
     * 임시 secret 검증 시 사용됩니다.
     */
    public boolean verifyMobileOTPWithSecret(String username, String inputOtp, String secret) {
        java.util.logging.Logger logger = java.util.logging.Logger.getLogger(OTPService.class.getName());
        
        if (secret == null) {
            logger.warning("Secret이 null임 for user: " + username);
            return false;
        }
        
        try {
            int code = Integer.parseInt(inputOtp);
            
            long currentTime = System.currentTimeMillis();
            // logger.info("Mobile OTP Current Time: " + new java.util.Date(currentTime));
            
            boolean result = authenticator.authorize(secret, code);
            
            if (!result) {
                try {
                    int currentValidCode = authenticator.getTotpPassword(secret);
                    logger.info("현재 시간에 유효한 코드: " + currentValidCode);
                } catch (Exception e) {
                    logger.warning("유효한 코드 생성 실패: " + e.getMessage());
                }
            }
            
            return result;
        } catch (NumberFormatException e) {
            logger.warning("OTP 코드 파싱 실패: " + e.getMessage());
            return false;
        }
    }
    
    /**
     * Mobile Secret을 영구 저장합니다.
     * OTP 검증 성공 후 호출됩니다.
     */
    public void saveMobileSecretPermanently(String username, String secret) {
        java.util.logging.Logger logger = java.util.logging.Logger.getLogger(OTPService.class.getName());
        
        TwoPassAuthGlobalConfiguration config = TwoPassAuthGlobalConfiguration.get();
        config.setUserMobileSecret(username, secret);
        // logger.info("Mobile Secret 영구 저장 완료: " + username);
    }
    
    public String generateQRCodeUrl(String username, String secret) {
        // 라이선스 검증: Mobile OTP는 유료 라이선스 필요
        TwoPassAuthGlobalConfiguration config = TwoPassAuthGlobalConfiguration.get();
        if (!config.isPremiumFeaturesEnabled()) {
            java.util.logging.Logger.getLogger(OTPService.class.getName())
                .warning("QR 코드 URL 생성 시도되었지만 유료 라이선스가 없음: " + username);
            return null;
        }
        
        String issuer = "Jenkins";
        String accountName = username + "@" + getJenkinsUrl();
        
        return String.format(
            "otpauth://totp/%s?secret=%s&issuer=%s",
            accountName, secret, issuer
        );
    }
    
    public void resetUserTwoPass(String username) {
        emailOtpStore.remove(username);
        TwoPassAuthGlobalConfiguration config = TwoPassAuthGlobalConfiguration.get();
        config.removeUserMobileSecret(username);
    }
    
    private String getJenkinsUrl() {
        Jenkins jenkins = Jenkins.get();
        String rootUrl = jenkins.getRootUrl();
        
        if (rootUrl != null && !rootUrl.isEmpty()) {
            return rootUrl.replaceAll("^https?://", "").replaceAll(":[0-9]+", "");
        }
        
        return "localhost";
    }
    
    private static class EmailOTP {
        final String otp;
        final long expirationTime;
        
        EmailOTP(String otp, long expirationTime) {
            this.otp = otp;
            this.expirationTime = expirationTime;
        }
    }
    
    public long getEmailOTPRemainingTime(String username) {
        EmailOTP storedOtp = emailOtpStore.get(username);
        
        if (storedOtp == null) {
            return 0;
        }
        
        long remaining = storedOtp.expirationTime - System.currentTimeMillis();
        return Math.max(0, remaining);
    }
    
    public boolean hasValidEmailOTP(String username) {
        return getEmailOTPRemainingTime(username) > 0;
    }
    
    public boolean hasMobileSecret(String username) {
        TwoPassAuthGlobalConfiguration config = TwoPassAuthGlobalConfiguration.get();
        return config.getUserMobileSecret(username) != null;
    }
}
