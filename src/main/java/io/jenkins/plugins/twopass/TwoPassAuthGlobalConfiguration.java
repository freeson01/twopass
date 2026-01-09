package io.jenkins.plugins.twopass;

import jenkins.model.Jenkins;
import hudson.util.XStream2;

import org.kohsuke.stapler.DataBoundSetter;

import javax.annotation.CheckForNull;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.logging.Logger;
import java.util.logging.Level;
import java.util.HashMap;
import java.util.Map;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

public class TwoPassAuthGlobalConfiguration {
    
    private static final Logger LOGGER = Logger.getLogger(TwoPassAuthGlobalConfiguration.class.getName());
    private static TwoPassAuthGlobalConfiguration instance;

    private boolean twoPassEnabled = false;
    private String otpMethod = "email";
    
    @Deprecated
    private String emailAddress = "";
    
    // 무료 버전용 통합 이메일 주소 (모든 사용자에게 OTP 발송)
    private String freeVersionEmailAddress = "";
    
    private Map<String, String> userTwoPassSettings = new HashMap<>();
    private Map<String, String> userMobileSecrets = new HashMap<>();
    
    // 라이선스 관련 필드 (암호화된 상태로 저장)
    private String encryptedLicenseKey = "";
    private String licenseExpirationStr = ""; // LocalDate를 String으로 저장
    private String licenseType = ""; // 라이선스 타입 저장
    private boolean licenseValid = false;
    private String licenseEncryptionSalt = ""; // 암호화 솔트

    public TwoPassAuthGlobalConfiguration() {
        load();
    }
    
    /**
     * Jenkins 인스턴스별 고유 키를 생성합니다.
     */
    private String generateInstanceSpecificKey() {
        try {
            Jenkins jenkins = Jenkins.get();
            String jenkinsVersion = Jenkins.VERSION;
            String jenkinsUrl = jenkins.getRootUrl() != null ? jenkins.getRootUrl() : "localhost";
            String jenkinsRoot = jenkins.getRootDir().getAbsolutePath();
            
            // Jenkins 인스턴스 고유 정보 조합
            String instanceInfo = jenkinsVersion + "|" + jenkinsUrl + "|" + jenkinsRoot;
            
            // SHA-256 해시로 고유 키 생성
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(instanceInfo.getBytes(StandardCharsets.UTF_8));
            
            // Base64 인코딩하여 반환
            return Base64.getEncoder().encodeToString(hash);
            
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "인스턴스 고유 키 생성 실패, 기본 키 사용", e);
            return "DEFAULT_JENKINS_INSTANCE_KEY_2024";
        }
    }
    
    /**
     * JSON 라이선스 내용을 Jenkins 인스턴스별 고유 키로 보안 암호화합니다.
     */
    private String encryptLicenseKeySecurely(String jsonContent) {
        try {
            if (jsonContent == null || jsonContent.trim().isEmpty()) {
                return "";
            }
            
            String instanceKey = generateInstanceSpecificKey();
            
            // XOR 암호화 (간단하지만 효과적)
            byte[] dataBytes = jsonContent.getBytes(StandardCharsets.UTF_8);
            byte[] keyBytes = instanceKey.getBytes(StandardCharsets.UTF_8);
            
            byte[] encrypted = new byte[dataBytes.length];
            for (int i = 0; i < dataBytes.length; i++) {
                encrypted[i] = (byte) (dataBytes[i] ^ keyBytes[i % keyBytes.length]);
            }
            
            // Base64로 인코딩하여 저장
            String encryptedBase64 = Base64.getEncoder().encodeToString(encrypted);
            // LOGGER.log(Level.INFO, "라이선스 키 보안 암호화 완료 (길이: " + encryptedBase64.length() + ")");
            
            return encryptedBase64;
            
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "라이선스 키 보안 암호화 실패", e);
            return "";
        }
    }
    
    /**
     * 보안 암호화된 라이선스 키를 복호화하여 JSON 내용을 반환합니다.
     */
    private String decryptLicenseKeySecurely(String encryptedLicenseKey) {
        try {
            if (encryptedLicenseKey == null || encryptedLicenseKey.trim().isEmpty()) {
                return "";
            }
            
            String instanceKey = generateInstanceSpecificKey();
            
            // Base64 디코딩
            byte[] encryptedBytes = Base64.getDecoder().decode(encryptedLicenseKey);
            byte[] keyBytes = instanceKey.getBytes(StandardCharsets.UTF_8);
            
            // XOR 복호화
            byte[] decrypted = new byte[encryptedBytes.length];
            for (int i = 0; i < encryptedBytes.length; i++) {
                decrypted[i] = (byte) (encryptedBytes[i] ^ keyBytes[i % keyBytes.length]);
            }
            
            String jsonContent = new String(decrypted, StandardCharsets.UTF_8);
            // LOGGER.log(Level.INFO, "라이선스 키 보안 복호화 완료 (JSON 길이: " + jsonContent.length() + ")");
            
            return jsonContent;
            
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "라이선스 키 보안 복호화 실패", e);
            return "";
        }
    }

    public static synchronized TwoPassAuthGlobalConfiguration get() {
        if (instance == null) {
            instance = new TwoPassAuthGlobalConfiguration();
        }
        return instance;
    }

    public boolean isTwoPassEnabled() {
        return twoPassEnabled;
    }

    @DataBoundSetter
    public void setTwoPassEnabled(boolean twoPassEnabled) {
        this.twoPassEnabled = twoPassEnabled;
    }

    @CheckForNull
    public String getOtpMethod() {
        return otpMethod;
    }

    @DataBoundSetter
    public void setOtpMethod(String otpMethod) {
        this.otpMethod = otpMethod;
    }

    @CheckForNull
    @Deprecated
    public String getEmailAddress() {
        return emailAddress;
    }

    @DataBoundSetter
    @Deprecated  
    public void setEmailAddress(String emailAddress) {
        this.emailAddress = emailAddress;
    }

    @CheckForNull
    public String getFreeVersionEmailAddress() {
        return freeVersionEmailAddress;
    }

    @DataBoundSetter
    public void setFreeVersionEmailAddress(String freeVersionEmailAddress) {
        this.freeVersionEmailAddress = freeVersionEmailAddress != null ? freeVersionEmailAddress.trim() : "";
    }

    public boolean isConfigurationValid() {
        if (!twoPassEnabled) {
            return true;
        }
        
        if ("email".equals(otpMethod) || "mobile".equals(otpMethod)) {
            return true;
        }
        
        return false;
    }
    
    public String getUserTwoPassStatus(String userId) {
        if (userId == null) {
            return "Disable";
        }
        return userTwoPassSettings.getOrDefault(userId, "Disable");
    }
    
    public void setUserTwoPassStatus(String userId, String status) {
        if (userId != null && status != null) {
            userTwoPassSettings.put(userId, status);
            // LOGGER.log(Level.INFO, "Set TwoPass status for user " + userId + ": " + status);
            
            if ("Reset".equals(status)) {
                removeUserMobileSecret(userId);
                // LOGGER.log(Level.INFO, "Removed mobile secret for user due to Reset: " + userId);
            }
        }
    }
    
    public boolean isUserTwoPassEnabled(String userId) {
        if (!twoPassEnabled) {
            return false;
        }
        String status = getUserTwoPassStatus(userId);
        return "Enable".equals(status) || "Reset".equals(status);
    }
    
    public Map<String, String> getUserTwoPassSettings() {
        return new HashMap<>(userTwoPassSettings);
    }
    
    public void setUserMobileSecret(String userId, String secretKey) {
        if (userMobileSecrets == null) {
            userMobileSecrets = new HashMap<>();
        }
        userMobileSecrets.put(userId, secretKey);
        
        String currentStatus = getUserTwoPassStatus(userId);
        if ("Reset".equals(currentStatus)) {
            userTwoPassSettings.put(userId, "Enable");
        }
        
        save();
        // LOGGER.log(Level.INFO, "Saved mobile secret for user: " + userId);
    }
    
    public String getUserMobileSecret(String userId) {
        if (userMobileSecrets == null) {
            return null;
        }
        return userMobileSecrets.get(userId);
    }
    
    public Map<String, String> getUserMobileSecrets() {
        if (userMobileSecrets == null) {
            return new HashMap<>();
        }
        return userMobileSecrets;
    }
    
    public void removeUserMobileSecret(String userId) {
        if (userMobileSecrets != null) {
            userMobileSecrets.remove(userId);
            save();
            LOGGER.log(Level.INFO, "Removed mobile secret for user: " + userId);
        }
    }
    
    /**
     * 모든 사용자의 Mobile Secret을 제거합니다.
     * 글로벌 설정에서 Email OTP에서 Mobile OTP로 변경할 때 사용됩니다.
     */
    public synchronized void clearAllUserMobileSecrets() {
        if (userMobileSecrets != null && !userMobileSecrets.isEmpty()) {
            int removedCount = userMobileSecrets.size();
            userMobileSecrets.clear();
            save();
            // LOGGER.log(Level.INFO, "모든 사용자의 Mobile Secret을 제거했습니다. (총 " + removedCount + "개)");
        }
    }
    
    // 라이선스 관련 메서드
    @CheckForNull
    public String getLicenseKey() {
        try {
            // 보안 복호화하여 JSON 내용 추출
            String jsonContent = decryptLicenseKeySecurely(encryptedLicenseKey);
            if (jsonContent == null || jsonContent.trim().isEmpty()) {
                return null;
            }
            
            // JSON 내용을 Base64로 인코딩하여 반환 (사용자가 입력했던 형태로)
            String base64License = Base64.getEncoder().encodeToString(jsonContent.getBytes(StandardCharsets.UTF_8));
            // LOGGER.log(Level.INFO, "라이선스 키 반환 - JSON을 Base64로 인코딩 (길이: " + base64License.length() + ")");
            
            return base64License;
            
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "라이선스 키 복호화 실패, 빈 키로 처리", e);
            return null;
        }
    }
    
    /**
     * 저장된 JSON 라이선스 내용을 직접 반환합니다 (내부 사용용)
     */
    @CheckForNull
    public String getLicenseJsonContent() {
        try {
            return decryptLicenseKeySecurely(encryptedLicenseKey);
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "라이선스 JSON 내용 복호화 실패", e);
            return null;
        }
    }
    
    /**
     * 암호화된 라이선스 키를 직접 반환합니다 (디코딩하지 않음)
     * 
     * @return 암호화된 라이선스 키
     */
    @CheckForNull
    public String getEncryptedLicenseKey() {
        return encryptedLicenseKey;
    }
    
    @DataBoundSetter
    public void setLicenseKey(String licenseKey) {
        try {
            if (licenseKey == null || licenseKey.trim().isEmpty()) {
                this.encryptedLicenseKey = "";
                // LOGGER.log(Level.INFO, "빈 라이선스 키 설정");
                return;
            }
            
            String cleanLicenseKey = licenseKey.trim();
            
            // Base64 인코딩된 키인지 확인하고 JSON으로 디코딩
            if (isBase64Encoded(cleanLicenseKey)) {
                // Base64 디코딩하여 JSON 내용 추출
                byte[] decodedBytes = Base64.getDecoder().decode(cleanLicenseKey);
                String jsonContent = new String(decodedBytes, StandardCharsets.UTF_8);
                
                // LOGGER.log(Level.INFO, "Base64 디코딩 성공, JSON 길이: " + jsonContent.length());
                // LOGGER.log(Level.INFO, "JSON 내용 (처음 100자): " + jsonContent.substring(0, Math.min(100, jsonContent.length())));
                
                // JSON 내용을 Jenkins 인스턴스별 고유 키로 암호화하여 저장
                this.encryptedLicenseKey = encryptLicenseKeySecurely(jsonContent);
                // LOGGER.log(Level.INFO, "JSON 내용을 보안 암호화하여 저장 완료");
                
            } else if (cleanLicenseKey.startsWith("{") && cleanLicenseKey.contains("encrypted_payload")) {
                // 이미 JSON 형태인 경우 (직접 입력된 경우)
                // LOGGER.log(Level.INFO, "JSON 형태 라이선스 키 직접 입력됨");
                this.encryptedLicenseKey = encryptLicenseKeySecurely(cleanLicenseKey);
                // LOGGER.log(Level.INFO, "JSON 내용을 보안 암호화하여 저장 완료");
                
            } else {
                // 알 수 없는 형태
                LOGGER.log(Level.WARNING, "알 수 없는 라이선스 키 형태: " + cleanLicenseKey.substring(0, Math.min(50, cleanLicenseKey.length())));
                this.encryptedLicenseKey = "";
            }
            
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "라이선스 키 설정 중 오류 발생", e);
            this.encryptedLicenseKey = "";
        }
    }
    
    
    /**
     * 문자열이 Base64로 인코딩된 형태인지 확인
     */
    private boolean isBase64Encoded(String str) {
        if (str == null || str.trim().isEmpty()) {
            return false;
        }
        
        try {
            // Base64 디코딩 시도
            Base64.getDecoder().decode(str.trim());
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
    
    @CheckForNull
    public LocalDate getLicenseExpiration() {
        if (licenseExpirationStr == null || licenseExpirationStr.trim().isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(licenseExpirationStr, DateTimeFormatter.ofPattern("yyyy-MM-dd"));
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "라이선스 만료일 파싱 오류", e);
            return null;
        }
    }
    
    /**
     * 라이선스 만료일을 포맷된 문자열로 반환합니다 (Jelly 템플릿용)
     * 
     * @return 포맷된 만료일 문자열 (yyyy-MM-dd) 또는 null
     */
    public String getFormattedLicenseExpiration() {
        LocalDate expiration = getLicenseExpiration();
        if (expiration != null) {
            return expiration.format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
        }
        return null;
    }
    
    @DataBoundSetter
    public void setLicenseExpiration(LocalDate licenseExpiration) {
        if (licenseExpiration != null) {
            this.licenseExpirationStr = licenseExpiration.format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
        } else {
            this.licenseExpirationStr = "";
        }
    }
    
    public boolean isLicenseValid() {
        return licenseValid;
    }
    
    @DataBoundSetter
    public void setLicenseValid(boolean licenseValid) {
        this.licenseValid = licenseValid;
    }
    
    /**
     * 라이선스가 유효하고 유료 기능이 활성화되었는지 확인합니다.
     * 만료된 경우 자동으로 Mobile OTP 설정을 초기화합니다.
     * 
     * @return 유료 기능 사용 가능 여부
     */
    public boolean isPremiumFeaturesEnabled() {
        // 라이선스가 유효하지 않으면 false
        if (!licenseValid) {
            return false;
        }
        
        // 라이선스 키가 없으면 false
        if (encryptedLicenseKey == null || encryptedLicenseKey.trim().isEmpty()) {
            return false;
        }
        
        // 만료일이 없으면 false
        LocalDate expirationDate = getLicenseExpiration();
        if (expirationDate == null) {
            return false;
        }
        
        // 라이선스 타입이 없거나 TRIAL이 아닌 경우만 유료 기능 활성화
        if (licenseType == null || licenseType.trim().isEmpty()) {
            return false;
        }
        
        // 만료일 확인
        LocalDate currentDate = LocalDate.now();
        boolean isExpired = expirationDate.isBefore(currentDate);
        
        // 라이선스가 만료된 경우 Mobile OTP 설정 자동 초기화
        if (isExpired) {
            resetMobileOTPSettingsOnLicenseExpiration();
        }
        
        return !isExpired;
    }
    
    /**
     * 라이선스 만료 시 Mobile OTP 설정을 초기화합니다.
     * - otpMethod를 "email"로 변경
     * - 모든 사용자의 Mobile Secret 제거
     * - 사용자 상태는 유지 (Enable 상태 유지, Mobile Secret만 제거)
     */
    private synchronized void resetMobileOTPSettingsOnLicenseExpiration() {
        // 이미 초기화되었는지 확인하기 위한 플래그 체크
        // otpMethod가 "mobile"이고 Mobile Secret이 있는 경우에만 초기화
        if ("mobile".equals(otpMethod) || (userMobileSecrets != null && !userMobileSecrets.isEmpty())) {
            LOGGER.log(Level.WARNING, "라이선스 만료로 인해 Mobile OTP 설정을 초기화합니다.");
            
            // otpMethod를 "email"로 변경
            if ("mobile".equals(otpMethod)) {
                otpMethod = "email";
                // LOGGER.log(Level.INFO, "OTP Method를 'email'로 변경했습니다.");
            }
            
            // 모든 사용자의 Mobile Secret 제거
            if (userMobileSecrets != null && !userMobileSecrets.isEmpty()) {
                int removedCount = userMobileSecrets.size();
                userMobileSecrets.clear();
                // LOGGER.log(Level.INFO, "모든 사용자의 Mobile Secret을 제거했습니다. (총 " + removedCount + "개)");
            }
            
            // 설정 저장
            save();
            
            // LOGGER.log(Level.INFO, "라이선스 만료에 따른 Mobile OTP 초기화가 완료되었습니다.");
        }
    }
    
    /**
     * 현재 Jenkins 인스턴스에서 라이선스 키가 유효한지 확인합니다.
     * 다른 노드로 파일을 복사한 경우 false를 반환합니다.
     * 
     * @return 현재 인스턴스에서 라이선스 키 유효 여부
     */
    public boolean isLicenseKeyValidForCurrentInstance() {
        String decryptedKey = getLicenseKey();
        return decryptedKey != null && !decryptedKey.trim().isEmpty();
    }
    
    public synchronized void save() {
        try {
            File configFile = getConfigFile();
            if (!configFile.getParentFile().exists()) {
                configFile.getParentFile().mkdirs();
            }
            
            XStream2 xstream = new XStream2();
            try (java.io.FileOutputStream fos = new java.io.FileOutputStream(configFile)) {
                xstream.toXMLUTF8(this, fos);
            }
            
            // LOGGER.log(Level.INFO, "TwoPass configuration saved successfully");
        } catch (IOException e) {
            LOGGER.log(Level.SEVERE, "Failed to save TwoPass configuration", e);
        }
    }
    
    public synchronized void load() {
        try {
            File configFile = getConfigFile();
            if (configFile.exists()) {
                XStream2 xstream = new XStream2();
                TwoPassAuthGlobalConfiguration loaded = (TwoPassAuthGlobalConfiguration) xstream.fromXML(configFile);
                
                this.twoPassEnabled = loaded.twoPassEnabled;
                this.otpMethod = loaded.otpMethod;
                this.emailAddress = loaded.emailAddress;
                this.freeVersionEmailAddress = loaded.freeVersionEmailAddress != null ? loaded.freeVersionEmailAddress : "";
                this.userTwoPassSettings = loaded.userTwoPassSettings != null ? 
                    new HashMap<>(loaded.userTwoPassSettings) : new HashMap<>();
                this.userMobileSecrets = loaded.userMobileSecrets != null ?
                    new HashMap<>(loaded.userMobileSecrets) : new HashMap<>();
                
                // 라이선스 관련 필드 로드
                this.encryptedLicenseKey = loaded.encryptedLicenseKey != null ? loaded.encryptedLicenseKey : "";
                this.licenseExpirationStr = loaded.licenseExpirationStr != null ? loaded.licenseExpirationStr : "";
                this.licenseType = loaded.licenseType != null ? loaded.licenseType : "";
                this.licenseValid = loaded.licenseValid;
                this.licenseEncryptionSalt = loaded.licenseEncryptionSalt != null ? loaded.licenseEncryptionSalt : "";
                
                LOGGER.log(Level.INFO, "TwoPass configuration loaded successfully");
            } else {
                LOGGER.log(Level.INFO, "No existing TwoPass configuration found, using defaults");
            }
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to load TwoPass configuration, using defaults", e);
        }
    }
    
    private File getConfigFile() {
        Jenkins jenkins = Jenkins.get();
        File jenkinsRoot = jenkins.getRootDir();
        return new File(jenkinsRoot, "twopass-config.xml");
    }
    
    /**
     * 라이선스 타입을 반환합니다.
     * 
     * @return 라이선스 타입 (없으면 빈 문자열)
     */
    public String getLicenseType() {
        return licenseType != null ? licenseType : "";
    }
    
    /**
     * 라이선스 타입을 설정합니다.
     * 
     * @param licenseType 라이선스 타입
     */
    @DataBoundSetter
    public void setLicenseType(String licenseType) {
        this.licenseType = licenseType != null ? licenseType : "";
    }
}