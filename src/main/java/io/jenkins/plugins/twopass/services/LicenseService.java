package io.jenkins.plugins.twopass.services;

import io.jenkins.plugins.twopass.TwoPassAuthGlobalConfiguration;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.security.Signature;
import java.security.PublicKey;
import java.security.KeyFactory;
import java.security.spec.X509EncodedKeySpec;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.logging.Logger;
import java.util.logging.Level;
import net.sf.json.JSONObject;

/**
 * 라이선스 키 관리 및 검증을 담당하는 서비스 클래스
 */
public class LicenseService {
    
    private static final Logger LOGGER = Logger.getLogger(LicenseService.class.getName());
    private static LicenseService instance;
    
    // Python 라이선스 생성기와 공유하는 시크릿 키
    private static final String SECRET_KEY = "TwoPassJenkinsPlugin2024SecretKey";
    private static final String GENERATION_KEY = "TwoPass_LICENSE_GENERATION_2024_SECRET";
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    
    // Ed25519 공개키 (Base64 인코딩)
    private static final String ED25519_PUBLIC_KEY = "MCowBQYDK2VwAyEAOZac9Asuu1uNcIcxftmGj0vbYL2Eos9NgcxFuyYjJuY="; // 실제 공개키로 교체 필요
    
    private LicenseService() {
    }
    
    public static synchronized LicenseService getInstance() {
        if (instance == null) {
            instance = new LicenseService();
        }
        return instance;
    }
    
    /**
     * 라이선스 키를 검증하고 저장합니다.
     * 
     * @param licenseKey 검증할 라이선스 키
     * @return 검증 결과
     */
    public LicenseVerificationResult verifyAndSaveLicense(String licenseKey) {
        try {
            if (licenseKey == null || licenseKey.trim().isEmpty()) {
                return new LicenseVerificationResult(false, "라이선스 키가 비어있습니다.", null);
            }
            
            // 라이선스 키 형식 검증 및 복호화
            LicenseInfo licenseInfo = parseLicenseKey(licenseKey.trim());
            if (licenseInfo == null) {
                return new LicenseVerificationResult(false, "유효한 라이선스 키를 입력해주세요.", null);
            }
            
            // 만료 날짜 검증
            LocalDate expirationDate = licenseInfo.getExpirationDate();
            LocalDate currentDate = LocalDate.now();
            
            if (expirationDate.isBefore(currentDate)) {
                return new LicenseVerificationResult(false, "라이선스가 만료되었습니다. (만료일: " + 
                    expirationDate.format(DateTimeFormatter.ofPattern("yyyy-MM-dd")) + ")", expirationDate);
            }
            
            // 유효한 라이선스인 경우 저장 (JSON 내용이 보안 암호화되어 저장됨)
            TwoPassAuthGlobalConfiguration config = TwoPassAuthGlobalConfiguration.get();
            config.setLicenseKey(licenseKey.trim()); // Base64 → JSON 변환 후 보안 암호화하여 저장
            config.setLicenseExpiration(expirationDate);
            config.setLicenseType(licenseInfo.getType()); // 라이선스 타입 저장
            config.setLicenseValid(true);
            config.save();
            
            // LOGGER.log(Level.INFO, "라이선스 키가 성공적으로 검증되고 보안 저장되었습니다. 만료일: " + expirationDate);
            
            return new LicenseVerificationResult(true, "라이선스가 성공적으로 검증되고 저장되었습니다.", expirationDate);
            
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "라이선스 키 검증 중 오류 발생", e);
            return new LicenseVerificationResult(false, "라이선스 키 검증 중 오류가 발생했습니다: " + e.getMessage(), null);
        }
    }
    
    /**
     * 현재 저장된 라이선스의 유효성을 확인합니다.
     * 
     * @return 라이선스 유효 여부
     */
    public boolean isLicenseValid() {
        try {
            TwoPassAuthGlobalConfiguration config = TwoPassAuthGlobalConfiguration.get();
            
            if (!config.isLicenseValid()) {
                return false;
            }
            
            LocalDate expirationDate = config.getLicenseExpiration();
            if (expirationDate == null) {
                return false;
            }
            
            LocalDate currentDate = LocalDate.now();
            boolean isValid = !expirationDate.isBefore(currentDate);
            
            // 만료된 경우 라이선스 상태 업데이트
            // Mobile OTP 초기화는 isPremiumFeaturesEnabled()에서 자동으로 처리됨
            if (!isValid && config.isLicenseValid()) {
                config.setLicenseValid(false);
                config.save();
                
                // isPremiumFeaturesEnabled() 호출하여 Mobile OTP 자동 초기화 트리거
                config.isPremiumFeaturesEnabled();
                
                LOGGER.log(Level.WARNING, "라이선스가 만료되어 상태를 업데이트했습니다. Mobile OTP 설정이 자동으로 초기화되었습니다.");
            }
            
            return isValid;
            
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "라이선스 유효성 확인 중 오류 발생", e);
            return false;
        }
    }
    
    /**
     * 현재 라이선스 만료일을 반환합니다.
     * 
     * @return 만료일 (없으면 null)
     */
    public LocalDate getLicenseExpirationDate() {
        TwoPassAuthGlobalConfiguration config = TwoPassAuthGlobalConfiguration.get();
        return config.getLicenseExpiration();
    }
    
    /**
     * GlobalConfiguration 인스턴스를 반환합니다 (Jelly 템플릿에서 사용)
     * 
     * @return GlobalConfiguration 인스턴스
     */
    public TwoPassAuthGlobalConfiguration getGlobalConfiguration() {
        return TwoPassAuthGlobalConfiguration.get();
    }
    
    /**
     * 라이선스 검증만 수행 (저장하지 않음)
     * 
     * @param licenseKey 검증할 라이선스 키
     * @return 검증 결과
     */
    public LicenseVerificationResult verifyLicenseOnly(String licenseKey) {
        try {
            if (licenseKey == null || licenseKey.trim().isEmpty()) {
                return new LicenseVerificationResult(false, "라이선스 키가 비어있습니다.", null);
            }
            
            // 라이선스 키 형식 검증 및 복호화
            LicenseInfo licenseInfo = parseLicenseKey(licenseKey.trim());
            if (licenseInfo == null) {
                return new LicenseVerificationResult(false, "유효한 라이선스 키를 입력해주세요.", null);
            }
            
            // 만료 날짜 검증
            LocalDate expirationDate = licenseInfo.getExpirationDate();
            LocalDate currentDate = LocalDate.now();
            
            if (expirationDate.isBefore(currentDate)) {
                return new LicenseVerificationResult(false, "라이선스가 만료되었습니다. (만료일: " + 
                    expirationDate.format(DateTimeFormatter.ofPattern("yyyy-MM-dd")) + ")", expirationDate);
            }
            
            // 검증만 수행하고 저장하지 않음
            // LOGGER.log(Level.INFO, "라이선스 키 검증 성공 (저장하지 않음). 만료일: " + expirationDate);
            
            return new LicenseVerificationResult(true, "라이선스가 성공적으로 검증되었습니다.", expirationDate);
            
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "라이선스 키 검증 중 오류 발생", e);
            return new LicenseVerificationResult(false, "라이선스 키 검증 중 오류가 발생했습니다: " + e.getMessage(), null);
        }
    }
    
    /**
     * 현재 라이선스 타입을 반환합니다.
     * 
     * @return 라이선스 타입 (없으면 null)
     */
    public String getLicenseType() {
        try {
            TwoPassAuthGlobalConfiguration config = TwoPassAuthGlobalConfiguration.get();
            String licenseType = config.getLicenseType();
            
            // 저장된 라이선스 타입이 있으면 반환
            if (licenseType != null && !licenseType.trim().isEmpty()) {
                return licenseType.trim();
            }
            
            // 저장된 타입이 없으면 JSON 내용에서 파싱 시도 (호환성)
            String jsonContent = config.getLicenseJsonContent();
            if (jsonContent == null || jsonContent.trim().isEmpty()) {
                return null;
            }
            
            LicenseInfo licenseInfo = parseJsonLicense(jsonContent);
            if (licenseInfo != null) {
                // 파싱된 타입을 저장해서 다음에 빠르게 조회 가능하도록
                config.setLicenseType(licenseInfo.getType());
                config.save();
                return licenseInfo.getType();
            }
            
            return null;
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "라이선스 타입 조회 중 오류 발생", e);
            return null;
        }
    }
    
    /**
     * 현재 라이선스 상태 정보를 반환합니다.
     * 
     * @return 라이선스 상태 정보
     */
    public String getLicenseStatusMessage() {
        TwoPassAuthGlobalConfiguration config = TwoPassAuthGlobalConfiguration.get();
        
        if (config.getLicenseKey() == null || config.getLicenseKey().trim().isEmpty()) {
            return "라이선스가 등록되지 않았습니다. (Free Edition - 이메일 OTP만 사용 가능)";
        }
        
        LocalDate expirationDate = config.getLicenseExpiration();
        if (expirationDate == null) {
            return "라이선스 정보가 유효하지 않습니다.";
        }
        
        LocalDate currentDate = LocalDate.now();
        if (expirationDate.isBefore(currentDate)) {
            return "라이선스가 만료되었습니다. (만료일: " + expirationDate.format(DateTimeFormatter.ofPattern("yyyy-MM-dd")) + ")";
        }
        
        long daysUntilExpiration = java.time.temporal.ChronoUnit.DAYS.between(currentDate, expirationDate);
        
        if (daysUntilExpiration <= 7) {
            return "라이선스가 곧 만료됩니다! (만료일: " + expirationDate.format(DateTimeFormatter.ofPattern("yyyy-MM-dd")) + 
                    ", " + daysUntilExpiration + "일 남음)";
        } else if (daysUntilExpiration <= 30) {
            return "라이선스가 유효합니다. (만료일: " + expirationDate.format(DateTimeFormatter.ofPattern("yyyy-MM-dd")) + 
                    ", " + daysUntilExpiration + "일 남음)";
        } else {
            return "라이선스가 유효합니다. (만료일: " + expirationDate.format(DateTimeFormatter.ofPattern("yyyy-MM-dd")) + ")";
        }
    }
    
    /**
     * 유료 기능 사용 가능 여부를 확인합니다.
     * 
     * @return 유료 기능 사용 가능 여부
     */
    public boolean isPremiumFeaturesEnabled() {
        return isLicenseValid();
    }
    
    /**
     * 라이선스를 초기화합니다.
     */
    public void clearLicense() {
        TwoPassAuthGlobalConfiguration config = TwoPassAuthGlobalConfiguration.get();
        config.setLicenseKey(""); // 빈 문자열로 설정하면 암호화된 빈 문자열이 저장됨
        config.setLicenseExpiration(null);
        config.setLicenseType(""); // 라이선스 타입도 초기화
        config.setLicenseValid(false);
        config.save();
        
        // LOGGER.log(Level.INFO, "라이선스가 초기화되었습니다.");
    }
    
    /**
     * Ed25519 서명을 검증합니다.
     * 
     * @param data 원본 데이터
     * @param signature 서명 (Base64 인코딩)
     * @return 검증 결과
     */
    private boolean verifyEd25519Signature(String data, String signature) {
        try {
            // BouncyCastle 프로바이더 등록
            java.security.Security.addProvider(new org.bouncycastle.jce.provider.BouncyCastleProvider());
            
            // 공개키 생성
            byte[] publicKeyBytes = Base64.getDecoder().decode(ED25519_PUBLIC_KEY);
            X509EncodedKeySpec keySpec = new X509EncodedKeySpec(publicKeyBytes);
            KeyFactory keyFactory = KeyFactory.getInstance("Ed25519", "BC");
            PublicKey publicKey = keyFactory.generatePublic(keySpec);
            
            // 서명 검증
            Signature sig = Signature.getInstance("Ed25519", "BC");
            sig.initVerify(publicKey);
            sig.update(data.getBytes(StandardCharsets.UTF_8));
            
            byte[] signatureBytes = Base64.getDecoder().decode(signature);
            return sig.verify(signatureBytes);
            
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Ed25519 서명 검증 실패", e);
            return false;
        }
    }
    
    /**
     * HMAC-SHA256을 사용하여 데이터의 해시를 계산합니다.
     * 
     * @param data 해시할 데이터
     * @param key 키
     * @return 해시값 (16진수 문자열)
     */
    private String calculateHmac(String data, String key) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            SecretKeySpec secretKeySpec = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM);
            mac.init(secretKeySpec);
            byte[] hash = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) {
                    hexString.append('0');
                }
                hexString.append(hex);
            }
            return hexString.toString();
            
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            LOGGER.log(Level.SEVERE, "HMAC 계산 오류", e);
            return null;
        }
    }
    
    /**
     * 라이선스 키를 파싱하여 정보를 추출합니다.
     * v3.0 JSON 형식만 지원합니다.
     * 
     * @param licenseKey 라이선스 키
     * @return 라이선스 정보 또는 null
     */
    private LicenseInfo parseLicenseKey(String licenseKey) {
        try {
            if (licenseKey == null || licenseKey.trim().isEmpty()) {
                return null;
            }
            
            licenseKey = licenseKey.trim();
            
            // v3.0 JSON 형식만 지원
            return parseJsonLicense(licenseKey);
            
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "라이선스 키 파싱 오류", e);
            return null;
        }
    }
    

    
    /**
     * 라이선스 키 파싱 - JSON 또는 XOR 암호화된 데이터 자동 감지
     */
    private LicenseInfo parseJsonLicense(String licenseKey) {
        try {
            // 라이선스 키가 이미 JSON인지 확인
            if (licenseKey.trim().startsWith("{")) {
                // JSON 형태 - v3.0 형식 확인
                String jsonContent = licenseKey.trim();
                // LOGGER.log(Level.INFO, "라이선스 키가 JSON 형태입니다. 길이: " + jsonContent.length());
                
                if (jsonContent.contains("\"encrypted_payload\"")) {
                    // LOGGER.log(Level.INFO, "v3.0 JSON 형식 라이선스 감지됨");
                    return parseV3JsonLicense(jsonContent);
                } else {
                    LOGGER.log(Level.WARNING, "JSON이지만 v3.0 형식이 아닙니다. encrypted_payload를 찾을 수 없음");
                    return null;
                }
            } else {
                // Base64로 인코딩된 데이터 - 다양한 형태 시도
                // LOGGER.log(Level.INFO, "라이선스 키 파싱 시작 - 입력 길이: " + licenseKey.length());
                
                // Base64 유효성 검사 및 정리
                String cleanLicenseKey = cleanBase64String(licenseKey);
                if (cleanLicenseKey.isEmpty()) {
                    LOGGER.log(Level.WARNING, "라이선스 키 검증 실패 - 유효하지 않은 형식");
                    return null;
                }
                
                try {
                    byte[] decodedBytes = Base64.getDecoder().decode(cleanLicenseKey);
                    String decodedContent = new String(decodedBytes, StandardCharsets.UTF_8);
                    // LOGGER.log(Level.INFO, "Base64 디코딩 성공, 길이: " + decodedContent.length());
                    // LOGGER.log(Level.INFO, "디코딩된 내용 (처음 100자): " + decodedContent.substring(0, Math.min(100, decodedContent.length())));
                    
                    // 디코딩된 내용이 JSON인지 확인
                    if (decodedContent.contains("\"encrypted_payload\"")) {
                        // LOGGER.log(Level.INFO, "Base64 디코딩 후 v3.0 JSON 형식 감지됨");
                        return parseV3JsonLicense(decodedContent);
                    } else if (decodedContent.contains("\"type\"")) {
                        // 간단한 JSON 형태
                        // LOGGER.log(Level.INFO, "Base64 디코딩 후 간단한 JSON 형식 감지됨");
                        return parseSimpleLicenseJson(decodedContent);
                    } else {
                        // XOR 암호화된 데이터로 처리 시도
                        // LOGGER.log(Level.INFO, "XOR 암호화된 데이터로 감지됨. 직접 파싱 시도");
                        LicenseInfo xorResult = parseXorEncryptedLicense(cleanLicenseKey);
                        if (xorResult != null) {
                            return xorResult;
                        }
                        
                        // XOR 복호화 실패시 원본 데이터를 JSON으로 시도
                        // LOGGER.log(Level.INFO, "XOR 복호화 실패. 원본 데이터를 JSON으로 시도");
                        if (licenseKey.contains("\"") || licenseKey.contains("{")) {
                            LicenseInfo jsonResult = parseSimpleLicenseJson(licenseKey);
                            if (jsonResult != null) {
                                return jsonResult;
                            }
                        }
                        
                        // 모든 방법 실패시 null 반환
                        LOGGER.log(Level.WARNING, "모든 파싱 방법 실패. 유효하지 않은 라이선스 키입니다.");
                        return null;
                    }
                } catch (IllegalArgumentException e) {
                    LOGGER.log(Level.WARNING, "Base64 디코딩 실패: " + e.getMessage());
                    return null;
                }
            }
            
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "라이선스 키 파싱 오류", e);
            return null;
        }
    }
    
    /**
     * XOR 암호화된 라이선스 직접 파싱
     */
    private LicenseInfo parseXorEncryptedLicense(String encryptedLicenseKey) {
        try {
            // XOR 복호화 시도
            String decrypted = xorDecrypt(encryptedLicenseKey, GENERATION_KEY);
            if (decrypted == null || decrypted.trim().isEmpty()) {
                LOGGER.log(Level.WARNING, "XOR 복호화 실패");
                return null;
            }
            
            // LOGGER.log(Level.INFO, "XOR 복호화 성공, 길이: " + decrypted.length());
            // LOGGER.log(Level.INFO, "복호화된 내용 (처음 100자): " + decrypted.substring(0, Math.min(100, decrypted.length())));
            
            // 복호화된 내용이 JSON인지 확인
            if (decrypted.contains("\"encrypted_payload\"")) {
                // LOGGER.log(Level.INFO, "XOR 복호화 후 v3.0 JSON 형식 감지됨");
                return parseV3JsonLicense(decrypted);
            } else if (decrypted.contains("\"type\"")) {
                // 간단한 JSON 형태 (라이선스 정보만 포함)
                // LOGGER.log(Level.INFO, "XOR 복호화 후 간단한 JSON 형식 감지됨");
                return parseSimpleLicenseJson(decrypted);
            } else {
                // 원시 데이터 형태 - 유효하지 않은 키로 간주
                LOGGER.log(Level.WARNING, "XOR 복호화 후 원시 데이터로 감지됨. 유효하지 않은 라이선스 키입니다.");
                return null;
            }
            
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "XOR 암호화된 라이선스 파싱 오류", e);
            return null;
        }
    }
    
    /**
     * 간단한 JSON 형태 라이선스 파싱
     */
    private LicenseInfo parseSimpleLicenseJson(String jsonContent) {
        try {
            // 간단한 JSON 파싱은 v3.0 형식이 아니므로 지원하지 않음
            LOGGER.log(Level.WARNING, "간단한 JSON 형태는 지원하지 않습니다. v3.0 형식의 라이선스 키를 입력해주세요.");
            return null;
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "간단한 JSON 라이선스 파싱 오류", e);
            return null;
        }
    }
    
    /**
     * Base64 문자열 정리 및 검증
     */
    private String cleanBase64String(String input) {
        if (input == null || input.trim().isEmpty()) {
            LOGGER.log(Level.WARNING, "입력된 라이선스 키가 비어있습니다.");
            return "";
        }
        
        String original = input.trim();
        
        // 최소 길이 검증 (Base64로 인코딩된 JSON은 최소 100자 이상이어야 함)
        if (original.length() < 100) {
            LOGGER.log(Level.WARNING, "라이선스 키가 너무 짧습니다. 입력 길이: " + original.length() + ", 최소 필요 길이: 100");
            return "";
        }
        
        // 공백과 줄바꿈만 제거 (보수적 접근)
        String cleaned = original.replaceAll("\\s+", "");
        
        // Base64 문자 비율 검증
        long validBase64Chars = cleaned.chars()
                .filter(c -> (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || 
                            (c >= '0' && c <= '9') || c == '+' || c == '/' || c == '=')
                .count();
        
        double validRatio = (double) validBase64Chars / cleaned.length();
        if (validRatio < 0.8) {
            LOGGER.log(Level.WARNING, "라이선스 키에 유효하지 않은 문자가 너무 많습니다. 유효 비율: " + String.format("%.2f", validRatio));
            return "";
        }
        
        // Base64 디코딩 시도
        try {
            Base64.getDecoder().decode(cleaned);
            // LOGGER.log(Level.INFO, "Base64 문자열 정리 완료 - 원본 길이: " + original.length() + ", 정리 후 길이: " + cleaned.length());
            return cleaned;
        } catch (IllegalArgumentException e) {
            LOGGER.log(Level.WARNING, "Base64 디코딩 실패: " + e.getMessage() + " - 원본 길이: " + original.length());
            return "";
        }
    }
    

    
    /**
     * v3.0 JSON 형식 라이선스 파싱 (암호화된 형식)
     */
    private LicenseInfo parseV3JsonLicense(String decodedJson) {
        try {
            // LOGGER.log(Level.INFO, "v3.0 라이선스 파싱 시작");
            
            // JSON 파싱을 사용해 안전하게 필드 추출
            JSONObject signedData;
            try {
                signedData = JSONObject.fromObject(decodedJson);
            } catch (Exception e) {
                LOGGER.log(Level.WARNING, "v3.0 라이선스 JSON 파싱 실패", e);
                return null;
            }
            
            if (!signedData.has("encrypted_payload")) {
                LOGGER.log(Level.WARNING, "v3.0 라이선스에서 encrypted_payload를 찾을 수 없음");
                return null;
            }
            String encryptedPayload = signedData.getString("encrypted_payload");
            // LOGGER.log(Level.INFO, "encrypted_payload 추출 성공, 길이: " + encryptedPayload.length());
            
            JSONObject signatureInfo = signedData.optJSONObject("signature_info");
            if (signatureInfo == null) {
                LOGGER.log(Level.WARNING, "v3.0 라이선스에서 signature_info를 찾을 수 없음");
                return null;
            }
            String verificationSignature = signatureInfo.optString("verification_signature", "");
            if (verificationSignature.isEmpty()) {
                LOGGER.log(Level.WARNING, "v3.0 라이선스에서 verification_signature를 찾을 수 없음");
                return null;
            }
            // LOGGER.log(Level.INFO, "verification_signature 추출 성공, 길이: " + verificationSignature.length());
            
            // XOR 복호화 (Python과 동일한 로직)
            // LOGGER.log(Level.INFO, "XOR 복호화 시작, GENERATION_KEY 길이: " + GENERATION_KEY.length());
            String decryptedJson = xorDecrypt(encryptedPayload, GENERATION_KEY);
            
            if (decryptedJson == null || decryptedJson.trim().isEmpty() || !looksLikeJson(decryptedJson)) {
                if (looksLikeJson(encryptedPayload)) {
                    LOGGER.log(Level.WARNING, "암호화되지 않은 payload 감지 - 호환성 모드로 처리합니다.");
                    decryptedJson = encryptedPayload;
                } else {
                    LOGGER.log(Level.WARNING, "v3.0 라이선스 복호화 실패");
                    return null;
                }
            }
            // else {
            //     LOGGER.log(Level.INFO, "XOR 복호화 성공, 복호화된 JSON 길이: " + decryptedJson.length());
            //     LOGGER.log(Level.INFO, "복호화된 JSON (처음 1000자): " + decryptedJson.substring(0, Math.min(1000, decryptedJson.length())));
            // }
            
            // 복호화된 JSON에서 라이선스 정보 추출
            JSONObject payloadObject;
            try {
                payloadObject = JSONObject.fromObject(decryptedJson);
            } catch (Exception e) {
                LOGGER.log(Level.WARNING, "복호화된 라이선스 JSON 파싱 실패", e);
                return null;
            }
            
            JSONObject licenseInfoObj = payloadObject.optJSONObject("license_info");
            if (licenseInfoObj == null) {
                LOGGER.log(Level.WARNING, "라이선스 정보(license_info)를 찾을 수 없음");
                return null;
            }
            
            // Ed25519 서명 검증 (새로운 보안 방식)
            String ed25519SignaturePattern = "\"ed25519_signature\":\"";
            int ed25519SignatureStart = decryptedJson.indexOf(ed25519SignaturePattern);
            if (ed25519SignatureStart != -1) {
                ed25519SignatureStart += ed25519SignaturePattern.length();
                int ed25519SignatureEnd = decryptedJson.indexOf("\"", ed25519SignatureStart);
                String ed25519Signature = decryptedJson.substring(ed25519SignatureStart, ed25519SignatureEnd);
                
                // Ed25519 서명 검증
                if (!verifyEd25519Signature(decryptedJson, ed25519Signature)) {
                    LOGGER.log(Level.WARNING, "v3.0 라이선스 Ed25519 서명 검증 실패");
                    return null;
                }
                // LOGGER.log(Level.INFO, "v3.0 라이선스 Ed25519 서명 검증 성공");
            } else {
                // 기존 HMAC 검증 (하위 호환성)
                String expectedVerificationSignature = calculateHmac(decryptedJson, SECRET_KEY);
                if (expectedVerificationSignature == null || !verificationSignature.equals(expectedVerificationSignature)) {
                    LOGGER.log(Level.WARNING, "v3.0 라이선스 HMAC 검증 서명 불일치");
                    LOGGER.log(Level.WARNING, "기대값: " + expectedVerificationSignature);
                    LOGGER.log(Level.WARNING, "실제값: " + verificationSignature);
                    return null;
                }
                // LOGGER.log(Level.INFO, "v3.0 라이선스 HMAC 검증 서명 일치");
            }
            
            // LOGGER.log(Level.INFO, "v3.0 라이선스 검증 서명 일치");
            
            // 타입 추출
            String licenseType = licenseInfoObj.optString("type", "TRIAL");
            
            // 만료일 추출
            String expiresAtStr = licenseInfoObj.optString("expires_at", null);
            if (expiresAtStr == null) {
                LOGGER.log(Level.WARNING, "v3.0 라이선스에서 만료일을 찾을 수 없음");
                LOGGER.log(Level.WARNING, "license_info JSON 내용: " + licenseInfoObj.toString());
                return null;
            }
            
            // LOGGER.log(Level.INFO, "만료일 추출 성공: " + expiresAtStr);
            
            // "2025-12-31 23:59:59 UTC" 형식에서 날짜만 추출
            String dateOnly = expiresAtStr.split(" ")[0];
            LocalDate expirationDate = LocalDate.parse(dateOnly, DateTimeFormatter.ofPattern("yyyy-MM-dd"));
            
            // LOGGER.log(Level.INFO, "v3.0 라이선스 파싱 성공 - 타입: " + licenseType + ", 만료일: " + expirationDate);
            return new LicenseInfo(licenseType, expirationDate);
            
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "v3.0 JSON 라이선스 파싱 오류", e);
            return null;
        }
    }
    
    /**
     * XOR 복호화 (Python과 동일한 로직)
     */
    private String xorDecrypt(String encryptedData, String key) {
        try {
            // LOGGER.log(Level.INFO, "XOR 복호화 시작 - 입력 길이: " + encryptedData.length() + ", 키 길이: " + key.length());
            
            // Python과 동일한 로직: Base64가 포함된 경우 디코딩부터 시도
            byte[] decodedData;
            boolean isBase64Input = false;
            
            try {
                decodedData = Base64.getDecoder().decode(encryptedData);
                isBase64Input = true;
                // LOGGER.log(Level.INFO, "Base64 디코딩 성공 - 바이트 길이: " + decodedData.length);
            } catch (Exception e) {
                // Base64 디코딩 실패시 원본 데이터 사용
                decodedData = encryptedData.getBytes(StandardCharsets.UTF_8);
                isBase64Input = false;
                // LOGGER.log(Level.INFO, "Base64 디코딩 실패, 원본 데이터 사용 - 바이트 길이: " + decodedData.length);
            }
            
            byte[] keyBytes = key.getBytes(StandardCharsets.UTF_8);
            // LOGGER.log(Level.INFO, "키 바이트 변환 성공 - 키 바이트 길이: " + keyBytes.length);
            
            // XOR 복호화
            byte[] result = new byte[decodedData.length];
            for (int i = 0; i < decodedData.length; i++) {
                result[i] = (byte) (decodedData[i] ^ keyBytes[i % keyBytes.length]);
            }
            
            String decrypted = new String(result, StandardCharsets.UTF_8);
            // LOGGER.log(Level.INFO, "XOR 복호화 완료 - 결과 길이: " + decrypted.length() + ", Base64 입력이었음: " + isBase64Input);
            
            return decrypted;
            
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "XOR 복호화 오류", e);
            return null;
        }
    }
    /**
     * 라이선스 정보 클래스
     */
    @SuppressWarnings("unused")
    private static class LicenseInfo {
        private final String type;
        private final LocalDate expirationDate;
        
        public LicenseInfo(String type, LocalDate expirationDate) {
            this.type = type;
            this.expirationDate = expirationDate;
        }
        
        public String getType() {
            return type;
        }
        
        public LocalDate getExpirationDate() {
            return expirationDate;
        }
    }
    
    private boolean looksLikeJson(String text) {
        if (text == null) {
            return false;
        }
        String trimmed = text.trim();
        return (!trimmed.isEmpty()) && (trimmed.startsWith("{") || trimmed.startsWith("["));
    }
    
    /**
     * 라이선스 검증 결과 클래스
     */
    public static class LicenseVerificationResult {
        private final boolean valid;
        private final String message;
        private final LocalDate expirationDate;
        
        public LicenseVerificationResult(boolean valid, String message, LocalDate expirationDate) {
            this.valid = valid;
            this.message = message;
            this.expirationDate = expirationDate;
        }
        
        public boolean isValid() {
            return valid;
        }
        
        public String getMessage() {
            return message;
        }
        
        public LocalDate getExpirationDate() {
            return expirationDate;
        }
    }
}
