package io.jenkins.plugins.twopass;

import hudson.Extension;
import hudson.model.ManagementLink;
import hudson.model.User;
import jenkins.model.Jenkins;
import org.kohsuke.stapler.HttpResponse;
import org.kohsuke.stapler.HttpResponses;
import org.kohsuke.stapler.QueryParameter;
import org.kohsuke.stapler.verb.POST;
import org.kohsuke.stapler.StaplerRequest;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.logging.Logger;
import io.jenkins.plugins.twopass.services.LicenseService;

@Extension
public class TwoPassAuthManagementLink extends ManagementLink {
    
    private static final Logger LOGGER = Logger.getLogger(TwoPassAuthManagementLink.class.getName());
    private static String cachedIconFileName = null;
    private static boolean iconChecked = false;
    
    public TwoPassAuthManagementLink() {
        // LOGGER.info("=== TwoPassAuthManagementLink initialized ===");
        // LOGGER.info("Display Name: " + getDisplayName());
        // LOGGER.info("URL Name: " + getUrlName());
        // LOGGER.info("Category: " + getCategory().toString());
        // LOGGER.info("Icon: " + getIconFileName());
    }

    @Override
    public String getIconFileName() {
        // 캐시된 아이콘 파일명이 있으면 바로 반환
        if (iconChecked && cachedIconFileName != null) {
            return cachedIconFileName;
        }
        
        // 커스텀 아이콘 경로 (절대 경로 형식)
        String customIcon = "/plugin/twopass-plugin/images/twoPassIcon.png";
        
        try {
            // Jenkins 플러그인 매니저를 통해 리소스 존재 확인
            Jenkins jenkinsInstance = Jenkins.get();
            if (jenkinsInstance != null) {
                javax.servlet.ServletContext servletContext = jenkinsInstance.servletContext;
                if (servletContext != null) {
                    // 웹 리소스 경로 확인
                    java.net.URL resourceUrl = servletContext.getResource(customIcon);
                    if (resourceUrl != null) {
                        cachedIconFileName = customIcon;
                        iconChecked = true;
                        // LOGGER.info("Custom PNG icon found, using: " + customIcon);
                        return cachedIconFileName;
                    } else {
                        // 플러그인 리소스 직접 확인 시도
                        hudson.PluginWrapper plugin = jenkinsInstance.getPluginManager().getPlugin("twopass-plugin");
                        if (plugin != null) {
                            // 리소스가 있으면 경로 반환 (실제 존재 여부는 브라우저에서 확인)
                            cachedIconFileName = customIcon;
                            iconChecked = true;
                            // LOGGER.info("Plugin found, using custom icon path: " + customIcon);
                            return cachedIconFileName;
                        }
                    }
                }
            }
        } catch (Exception e) {
            LOGGER.warning("Error checking for custom icon: " + e.getMessage());
        }
        
        // 파일을 찾지 못하면 커스텀 아이콘 경로를 직접 반환 (빌드에 포함되어 있으면 작동)
        cachedIconFileName = customIcon;
        iconChecked = true;
        // LOGGER.info("Using custom icon path (may not be visible if not included in build): " + customIcon);
        return cachedIconFileName;
    }

    @Override
    public String getUrlName() {
        return "two-pass-auth";
    }

    @Override
    public String getDisplayName() {
        return "TwoPass Config";
    }

    @Override
    public String getDescription() {
        return "Configure Two-Pass Authentication settings";
    }

    @Override
    public Category getCategory() {
        return Category.SECURITY;
    }

    @Override
    public boolean getRequiresConfirmation() {
        return false;
    }

    public boolean isApplicable() {
        boolean hasPermission = Jenkins.get().hasPermission(Jenkins.ADMINISTER);
        // LOGGER.info("TwoPass ManagementLink isApplicable check: " + hasPermission);
        return hasPermission;
    }

    public HttpResponse doIndex() {
        Jenkins.get().checkPermission(Jenkins.ADMINISTER);
        return HttpResponses.redirectTo("configure");
    }

    public TwoPassAuthGlobalConfiguration getConfigure() {
        Jenkins.get().checkPermission(Jenkins.ADMINISTER);
        return TwoPassAuthGlobalConfiguration.get();
    }

    @POST
    public HttpResponse doConfigSubmit(@QueryParameter boolean twoPassEnabled,
                                        @QueryParameter String otpMethod,
                                        @QueryParameter String freeVersionEmailAddress) {
        Jenkins.get().checkPermission(Jenkins.ADMINISTER);
        
        TwoPassAuthGlobalConfiguration config = TwoPassAuthGlobalConfiguration.get();
        String previousOtpMethod = config.getOtpMethod();
        
        // 라이선스 검증: Mobile OTP는 유료 라이선스 필요
        if ("mobile".equals(otpMethod) && !config.isPremiumFeaturesEnabled()) {
            LOGGER.warning("Mobile OTP 설정 시도되었지만 유료 라이선스가 없음. Email OTP로 변경됨.");
            otpMethod = "email";
        }
        
        config.setTwoPassEnabled(twoPassEnabled);
        config.setOtpMethod(otpMethod != null ? otpMethod : "email");
        
        // 무료 버전이고 Email OTP일 때 이메일 주소 필수 검증
        if (!config.isPremiumFeaturesEnabled() && "email".equals(otpMethod != null ? otpMethod : "email")) {
            String emailAddress = freeVersionEmailAddress != null ? freeVersionEmailAddress.trim() : "";
            if (emailAddress.isEmpty()) {
                LOGGER.warning("무료 버전 Email OTP 설정 시 이메일 주소가 비어있습니다.");
                try {
                    return HttpResponses.redirectTo("configure?error=" + java.net.URLEncoder.encode("Email is required.", "UTF-8"));
                } catch (java.io.UnsupportedEncodingException e) {
                    LOGGER.warning("URL 인코딩 오류: " + e.getMessage());
                    return HttpResponses.redirectTo("configure?error=Email is required.");
                }
            }
            config.setFreeVersionEmailAddress(emailAddress);
        }
        
        // Email OTP에서 Mobile OTP로 변경하는 경우, 모든 사용자의 Mobile Secret 제거하여 신규 QR 등록 화면 표시
        if ("email".equals(previousOtpMethod) && "mobile".equals(otpMethod)) {
            // LOGGER.info("Email OTP에서 Mobile OTP로 변경됨. 모든 사용자의 Mobile Secret을 제거하여 신규 QR 등록을 요구합니다.");
            config.clearAllUserMobileSecrets();
        }
        
        config.save();
        
        // LOGGER.info("TwoPass Global Configuration saved - Enabled: " + twoPassEnabled + ", Method: " + otpMethod + 
        //             ", Free Version Email: " + (freeVersionEmailAddress != null ? freeVersionEmailAddress : ""));
        
        return HttpResponses.redirectTo("configure");
    }
    
    public void doUserManagement() {
        Jenkins.get().checkPermission(Jenkins.ADMINISTER);
    }
    
    public List<User> getAllUsers() {
        Jenkins.get().checkPermission(Jenkins.ADMINISTER);
        return new ArrayList<>(User.getAll());
    }
    
    public String getUserTwoPassStatus(String userId) {
        TwoPassAuthGlobalConfiguration config = TwoPassAuthGlobalConfiguration.get();
        return config.getUserTwoPassStatus(userId);
    }
    
    @POST
    public HttpResponse doUserManagementSubmit(StaplerRequest request) {
        Jenkins.get().checkPermission(Jenkins.ADMINISTER);
        
        TwoPassAuthGlobalConfiguration config = TwoPassAuthGlobalConfiguration.get();
        
        // LOGGER.info("Saving user TwoPass settings from request parameters");
        
        Map<String, String[]> parameterMap = request.getParameterMap();
        for (Map.Entry<String, String[]> entry : parameterMap.entrySet()) {
            String key = entry.getKey();
            String[] values = entry.getValue();
            
            if (key.startsWith("user_") && values != null && values.length > 0) {
                String userId = key.substring(5);
                String value = values[0];
                
                if (!"".equals(value)) {
                    config.setUserTwoPassStatus(userId, value);
                    // LOGGER.info("Setting TwoPass for user " + userId + ": " + value);
                }
            }
        }
        
        config.save();
        
        return HttpResponses.redirectTo("userManagement");
    }
    
    // 라이선스 관리 관련 메서드들
    public void doLicenseManagement() {
        Jenkins.get().checkPermission(Jenkins.ADMINISTER);
    }
    
    public LicenseService getLicenseService() {
        Jenkins.get().checkPermission(Jenkins.ADMINISTER);
        return LicenseService.getInstance();
    }
    
    public String getCurrentLicenseStatus() {
        Jenkins.get().checkPermission(Jenkins.ADMINISTER);
        TwoPassAuthGlobalConfiguration config = TwoPassAuthGlobalConfiguration.get();
        
        // 현재 인스턴스에서 라이선스 키 유효성 확인
        boolean keyValidForInstance = config.isLicenseKeyValidForCurrentInstance();
        
        if (!keyValidForInstance) {
            return "- 보안 경고: 라이선스 키가 현재 Jenkins 인스턴스에서 유효하지 않습니다. 다른 노드에서 복사된 파일일 수 있습니다.";
        }
        
        return LicenseService.getInstance().getLicenseStatusMessage();
    }
    
    /**
     * 라이선스 만료일까지 남은 일수를 반환합니다 (Jelly 템플릿용)
     * 
     * @return 남은 일수 (만료되었거나 없으면 null)
     */
    public Long getDaysUntilLicenseExpiration() {
        Jenkins.get().checkPermission(Jenkins.ADMINISTER);
        TwoPassAuthGlobalConfiguration config = TwoPassAuthGlobalConfiguration.get();
        
        if (!config.isPremiumFeaturesEnabled()) {
            return null; // 무료 버전
        }
        
        java.time.LocalDate expirationDate = config.getLicenseExpiration();
        if (expirationDate == null) {
            return null;
        }
        
        java.time.LocalDate currentDate = java.time.LocalDate.now();
        if (expirationDate.isBefore(currentDate)) {
            return null; // 이미 만료됨
        }
        
        return java.time.temporal.ChronoUnit.DAYS.between(currentDate, expirationDate);
    }
    
    /**
     * 라이선스 만료 알림을 표시해야 하는지 확인합니다 (7일 전부터)
     * 
     * @return 알림 표시 여부
     */
    public boolean shouldShowLicenseExpirationWarning() {
        Long days = getDaysUntilLicenseExpiration();
        return days != null && days >= 0 && days <= 7;
    }
    
    public String getCurrentLicenseKey() {
        Jenkins.get().checkPermission(Jenkins.ADMINISTER);
        TwoPassAuthGlobalConfiguration config = TwoPassAuthGlobalConfiguration.get();
        try {
            String key = config.getLicenseKey();
            return key != null ? key : "";
        } catch (Exception e) {
            LOGGER.warning("라이선스 키 조회 중 오류 발생: " + e.getMessage());
            return "";
        }
    }
    
    @POST
    public HttpResponse doLicenseVerify(StaplerRequest request) {
        Jenkins.get().checkPermission(Jenkins.ADMINISTER);
        
        // Clear 버튼이 눌렸는지 확인
        if (request.getParameter("clear") != null) {
            return doLicenseClear();
        }
        
        // Save 버튼이 눌렸는지 확인
        if (request.getParameter("save") != null) {
            return doLicenseSave(request);
        }
        
        // Validate License 버튼이 눌렸는지 확인 (검증만 수행, 저장하지 않음)
        if (request.getParameter("validate") != null) {
            return doLicenseValidate(request);
        }
        
        // 기존 라이선스 검증 로직 (하위 호환성)
        String licenseKey = request.getParameter("licenseKey");
        
        if (licenseKey == null || licenseKey.trim().isEmpty()) {
            LOGGER.warning("라이선스 키가 제공되지 않았습니다.");
            return HttpResponses.redirectTo("licenseManagement?error=empty");
        }
        
        LicenseService licenseService = LicenseService.getInstance();
        LicenseService.LicenseVerificationResult result = licenseService.verifyAndSaveLicense(licenseKey.trim());
        
        try {
            if (result.isValid()) {
                // LOGGER.info("라이선스 검증 성공: " + result.getMessage());
                return HttpResponses.redirectTo("licenseManagement?success=" + java.net.URLEncoder.encode(result.getMessage(), "UTF-8"));
            } else {
                LOGGER.warning("라이선스 검증 실패: " + result.getMessage());
                return HttpResponses.redirectTo("licenseManagement?error=" + java.net.URLEncoder.encode(result.getMessage(), "UTF-8"));
            }
        } catch (java.io.UnsupportedEncodingException e) {
            LOGGER.warning("URL 인코딩 오류: " + e.getMessage());
            return HttpResponses.redirectTo("licenseManagement");
        }
    }
    
    /**
     * 라이선스 검증만 수행 (저장하지 않음) - 화면 갱신 없이 처리
     */
    private HttpResponse doLicenseValidate(StaplerRequest request) {
        String licenseKey = request.getParameter("licenseKey");
        
        if (licenseKey == null || licenseKey.trim().isEmpty()) {
            LOGGER.warning("라이선스 키가 제공되지 않았습니다.");
            try {
                return HttpResponses.redirectTo("licenseManagement?error=" + java.net.URLEncoder.encode("라이선스 키를 입력해주세요.", "UTF-8"));
            } catch (java.io.UnsupportedEncodingException e) {
                return HttpResponses.redirectTo("licenseManagement?error=라이선스 키를 입력해주세요.");
            }
        }
        
        LicenseService licenseService = LicenseService.getInstance();
        LicenseService.LicenseVerificationResult result = licenseService.verifyLicenseOnly(licenseKey.trim());
        
        try {
            if (result.isValid()) {
                // LOGGER.info("라이선스 검증 성공 (저장하지 않음): " + result.getMessage());
                return HttpResponses.redirectTo("licenseManagement?success=" + java.net.URLEncoder.encode("라이선스 검증 성공: " + result.getMessage(), "UTF-8"));
            } else {
                LOGGER.warning("라이선스 검증 실패: " + result.getMessage());
                return HttpResponses.redirectTo("licenseManagement?error=" + java.net.URLEncoder.encode(result.getMessage(), "UTF-8"));
            }
        } catch (java.io.UnsupportedEncodingException e) {
            LOGGER.warning("URL 인코딩 오류: " + e.getMessage());
            return HttpResponses.redirectTo("licenseManagement");
        }
    }
    
    /**
     * 라이선스 저장
     */
    private HttpResponse doLicenseSave(StaplerRequest request) {
        String licenseKey = request.getParameter("licenseKey");
        
        // 디버깅: 받은 라이선스 키 정보 로깅
        // LOGGER.info("doLicenseSave - 받은 라이선스 키: " + (licenseKey != null ? "길이=" + licenseKey.length() + ", 내용(처음 50자)=" + licenseKey.substring(0, Math.min(50, licenseKey.length())) : "null"));
        
        if (licenseKey == null || licenseKey.trim().isEmpty()) {
            LOGGER.warning("라이선스 키가 제공되지 않았습니다.");
            try {
                return HttpResponses.redirectTo("licenseManagement?error=" + java.net.URLEncoder.encode("라이선스 키를 입력해주세요.", "UTF-8"));
            } catch (java.io.UnsupportedEncodingException e) {
                return HttpResponses.redirectTo("licenseManagement?error=라이선스 키를 입력해주세요.");
            }
        }
        
        // 마스킹된 값인 경우 현재 저장된 라이선스 키를 사용
        if ("***HIDDEN***".equals(licenseKey.trim())) {
            // LOGGER.info("doLicenseSave - 마스킹된 값 감지, 현재 저장된 키 사용");
            TwoPassAuthGlobalConfiguration config = TwoPassAuthGlobalConfiguration.get();
            String currentLicenseKey = config.getLicenseKey();
            if (currentLicenseKey == null || currentLicenseKey.trim().isEmpty()) {
                LOGGER.warning("저장된 라이선스 키가 없습니다.");
                try {
                    return HttpResponses.redirectTo("licenseManagement?error=" + java.net.URLEncoder.encode("저장된 라이선스 키가 없습니다. 새로운 라이선스 키를 입력해주세요.", "UTF-8"));
                } catch (java.io.UnsupportedEncodingException e) {
                    return HttpResponses.redirectTo("licenseManagement?error=저장된 라이선스 키가 없습니다.");
                }
            }
            licenseKey = currentLicenseKey;
            // LOGGER.info("마스킹된 값을 현재 저장된 라이선스 키로 교체 (길이: " + licenseKey.length() + ")");
        }
        
        try {
            // LicenseService를 사용해서 검증과 저장을 동시에 수행
            LicenseService licenseService = LicenseService.getInstance();
            LicenseService.LicenseVerificationResult result = licenseService.verifyAndSaveLicense(licenseKey.trim());
            
            if (result.isValid()) {
                // LOGGER.info("라이선스가 성공적으로 저장되었습니다: " + result.getMessage());
                try {
                    return HttpResponses.redirectTo("licenseManagement?success=" + java.net.URLEncoder.encode("라이선스가 성공적으로 저장되었습니다.", "UTF-8"));
                } catch (java.io.UnsupportedEncodingException e) {
                    LOGGER.warning("URL 인코딩 오류: " + e.getMessage());
                    return HttpResponses.redirectTo("licenseManagement?success=라이선스가 성공적으로 저장되었습니다.");
                }
            } else {
                LOGGER.warning("라이선스 저장 실패: " + result.getMessage());
                try {
                    return HttpResponses.redirectTo("licenseManagement?error=" + java.net.URLEncoder.encode("라이선스 저장 실패.", "UTF-8"));
                } catch (java.io.UnsupportedEncodingException e) {
                    LOGGER.warning("URL 인코딩 오류: " + e.getMessage());
                    return HttpResponses.redirectTo("licenseManagement?error=라이선스 저장 실패.");
                }
            }
            
        } catch (Exception e) {
            LOGGER.warning("라이선스 저장 중 오류 발생: " + e.getMessage());
            try {
                return HttpResponses.redirectTo("licenseManagement?error=" + java.net.URLEncoder.encode("라이선스 저장 중 오류가 발생했습니다: " + e.getMessage(), "UTF-8"));
            } catch (java.io.UnsupportedEncodingException encodingException) {
                LOGGER.warning("URL 인코딩 오류: " + encodingException.getMessage());
                return HttpResponses.redirectTo("licenseManagement?error=라이선스 저장 중 오류가 발생했습니다");
            }
        }
    }
    
    @POST
    public HttpResponse doLicenseClear() {
        Jenkins.get().checkPermission(Jenkins.ADMINISTER);
        
        LicenseService licenseService = LicenseService.getInstance();
        licenseService.clearLicense();
        
        // LOGGER.info("라이선스가 초기화되었습니다.");
        try {
            return HttpResponses.redirectTo("licenseManagement?success=" + java.net.URLEncoder.encode("라이선스가 초기화되었습니다.", "UTF-8"));
        } catch (java.io.UnsupportedEncodingException e) {
            LOGGER.warning("URL 인코딩 오류: " + e.getMessage());
            return HttpResponses.redirectTo("licenseManagement");
        }
    }
}