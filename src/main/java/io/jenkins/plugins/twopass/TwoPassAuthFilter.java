package io.jenkins.plugins.twopass;

import hudson.init.Initializer;
import hudson.init.InitMilestone;
import hudson.util.PluginServletFilter;
import io.jenkins.plugins.twopass.services.EmailOTPService;
import io.jenkins.plugins.twopass.services.OTPService;
import io.jenkins.plugins.twopass.services.QRCodeService;
import jenkins.model.Jenkins;
import hudson.model.User;
import hudson.security.csrf.CrumbIssuer;

import javax.servlet.*;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.logging.Logger;
import java.util.logging.Level;

public class TwoPassAuthFilter implements Filter {
    
    private static final Logger LOGGER = Logger.getLogger(TwoPassAuthFilter.class.getName());
    
    private static final String TWO_PASS_AUTH_PENDING = "twoPassAuthPending";
    private static final String TWO_PASS_AUTH_COMPLETED = "twoPassAuthCompleted";
    private static final String TWO_PASS_AUTH_USERNAME = "twoPassAuthUsername";
    private static final String TWO_PASS_AUTH_METHOD = "twoPassAuthMethod";
    
    @Override
    public void init(FilterConfig filterConfig) throws ServletException {
    }
    
    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain) 
            throws IOException, ServletException {
        
        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;
        HttpSession session = httpRequest.getSession();
        
        String requestUri = httpRequest.getRequestURI();
        String method = httpRequest.getMethod();
        
        LOGGER.log(Level.FINE, "TwoPass Filter processing: " + method + " " + requestUri);
        
        // Level logLevel = (requestUri.contains("/widget/") && requestUri.contains("/ajax")) ? Level.FINE : Level.INFO;
        
        // LOGGER.log(logLevel, "=== URL Skip 체크 시작 ===");
        // LOGGER.log(logLevel, "Request URI: " + requestUri);
        
        boolean shouldSkip = shouldSkipFilter(requestUri);
        // LOGGER.log(logLevel, "Skip 여부 결과: " + shouldSkip);
        
        if (shouldSkip) {
            // LOGGER.log(logLevel, "URL Skip - TwoPass Not Checked: " + requestUri);
            chain.doFilter(request, response);
            return;
        }
        // else {
        //     LOGGER.log(Level.WARNING, "URL Skip Not Worked - TwoPass Check Proceed: " + requestUri);
        // }
        
        User currentUser = User.current();
        if (currentUser == null) {
            LOGGER.log(Level.FINE, "No current user, skipping TwoPass");
            chain.doFilter(request, response);
            return;
        }
        
        if ("anonymous".equals(currentUser.getId())) {
            LOGGER.log(Level.FINE, "Anonymous user, skipping TwoPass");
            chain.doFilter(request, response);
            return;
        }
        
        TwoPassAuthGlobalConfiguration config = TwoPassAuthGlobalConfiguration.get();
        if (config == null || !config.isTwoPassEnabled()) {
            // LOGGER.log(Level.INFO, "TwoPass Disabled State - Request Passed: " + requestUri);
            session.removeAttribute(TWO_PASS_AUTH_COMPLETED);
            session.removeAttribute(TWO_PASS_AUTH_PENDING);
            session.removeAttribute(TWO_PASS_AUTH_USERNAME);
            session.removeAttribute(TWO_PASS_AUTH_METHOD);
            chain.doFilter(request, response);
            return;
        }
        
        String otpMethod = config.getOtpMethod();
        if (otpMethod == null || otpMethod.trim().isEmpty()) {
            // LOGGER.log(Level.INFO, "OTP Method Not Set - Request Passed: " + requestUri);
            chain.doFilter(request, response);
            return;
        }
        
        // 라이선스 만료 시 Mobile OTP를 Email OTP로 자동 전환
        if ("mobile".equals(otpMethod) && !config.isPremiumFeaturesEnabled()) {
            // LOGGER.log(Level.WARNING, "라이선스 만료로 인해 Mobile OTP에서 Email OTP로 자동 전환됩니다.");
            otpMethod = "email";
        }
        
        String username = currentUser.getId();
        
        if (!config.isUserTwoPassEnabled(username)) {
            // LOGGER.log(Level.INFO, "TwoPass가 비활성화된 사용자 - 요청 통과: " + username + " -> " + requestUri);
            chain.doFilter(request, response);
            return;
        }
        
        // LOGGER.log(Level.INFO, "TwoPass required for user: " + username);
        
        Boolean twoPassCompleted = (Boolean) session.getAttribute(TWO_PASS_AUTH_COMPLETED);
        
        if (Boolean.TRUE.equals(twoPassCompleted)) {
            // LOGGER.log(Level.FINE, "TwoPass Already Completed - Request Passed: " + requestUri);
            chain.doFilter(request, response);
            return;
        }
        
        Boolean twoPassPending = (Boolean) session.getAttribute(TWO_PASS_AUTH_PENDING);
        // String sessionUsername = (String) session.getAttribute(TWO_PASS_AUTH_USERNAME);
        // String sessionMethod = (String) session.getAttribute(TWO_PASS_AUTH_METHOD);
        
        // LOGGER.log(Level.INFO, "=== TwoPass Session State Check ===");
        // LOGGER.log(Level.INFO, "Request URI: " + requestUri);
        // LOGGER.log(Level.INFO, "Session ID: " + session.getId());
        // LOGGER.log(Level.INFO, "Current User: " + username);
        // LOGGER.log(Level.INFO, "TwoPass 완료 플래그: " + twoPassCompleted);
        // LOGGER.log(Level.INFO, "TwoPass 대기 플래그: " + twoPassPending);
        // LOGGER.log(Level.INFO, "세션 저장 Username: " + sessionUsername);
        // LOGGER.log(Level.INFO, "세션 저장 Method: " + sessionMethod);
        // LOGGER.log(Level.INFO, "세션 생성 시간: " + new java.util.Date(session.getCreationTime()));
        // LOGGER.log(Level.INFO, "세션 최종 접근: " + new java.util.Date(session.getLastAccessedTime()));
        // LOGGER.log(Level.INFO, "세션 최대 유지시간: " + session.getMaxInactiveInterval() + "초");
        // LOGGER.log(Level.WARNING, "TwoPass Incomplete State - Authentication Required");
        
        if (!Boolean.TRUE.equals(twoPassPending)) {
            // LOGGER.log(Level.INFO, "Starting TwoPass process for user: " + username);
            // 라이선스 만료 시 자동으로 email로 전환된 메서드 사용
            session.setAttribute(TWO_PASS_AUTH_PENDING, true);
            session.setAttribute(TWO_PASS_AUTH_USERNAME, username);
            session.setAttribute(TWO_PASS_AUTH_METHOD, otpMethod);
        }
        
        if ("POST".equalsIgnoreCase(method) && 
            (requestUri.contains("twoPassAuth") || 
                "verify".equals(httpRequest.getParameter("action")) ||
                "sendEmail".equals(httpRequest.getParameter("action")) ||
                "setupMobile".equals(httpRequest.getParameter("action")))) {
            
            // LOGGER.log(Level.INFO, "Processing TwoPass request");
            handleTwoPassAuth(httpRequest, httpResponse, session, config);
            return;
        }
        
        // LOGGER.log(Level.INFO, "Showing TwoPass page");
        showTwoPassAuthPage(httpRequest, httpResponse, session, config);
    }
    
    private boolean shouldSkipFilter(String requestUri) {
        boolean skip = requestUri.contains("/static/") ||
                        requestUri.contains("/css/") ||
                        requestUri.contains("/js/") ||
                        requestUri.contains("/images/") ||
                        requestUri.contains("/favicon.ico") ||
                        requestUri.contains("/plugin/") ||
                        requestUri.startsWith("/adjuncts/") ||
                        requestUri.startsWith("/i18n/") ||
                        requestUri.startsWith("/resources/") ||
                        requestUri.contains("/jsbundles/") ||
                        requestUri.startsWith("/loginError") ||
                        requestUri.startsWith("/logout") ||
                        requestUri.startsWith("/login") ||
                        requestUri.contains("twoPassAuth") ||
                        requestUri.contains("TwoPassAuth") ||
                        requestUri.contains("two-pass-auth") ||
                        requestUri.startsWith("/widget/") ||
                        requestUri.contains("/ajax") ||
                        requestUri.contains("/contextMenu") ||
                        requestUri.startsWith("/administrativeMonitor/") ||
                        requestUri.contains("/diagnostics/") ||
                        requestUri.contains("/monitoring/");
        
        // LOGGER.log(logLevel, "Should skip " + requestUri + ": " + skip);
        return skip;
    }
    
    private void handleTwoPassAuth(HttpServletRequest request, HttpServletResponse response, 
                                        HttpSession session, TwoPassAuthGlobalConfiguration config) 
            throws IOException, ServletException {

        String username = (String) session.getAttribute(TWO_PASS_AUTH_USERNAME);
        String method = (String) session.getAttribute(TWO_PASS_AUTH_METHOD);
        String action = request.getParameter("action");
        
        if ("verify".equals(action)) {
            String otpCode = request.getParameter("otpCode");
            
            if (verifyOTPCode(username, method, otpCode, session)) {
                // LOGGER.log(Level.INFO, "=== TwoPass Authentication Success - Session State Set ===");
                // LOGGER.log(Level.INFO, "Username: " + username);
                // LOGGER.log(Level.INFO, "Method: " + method);
                // LOGGER.log(Level.INFO, "Session ID: " + session.getId());
                
                session.setAttribute(TWO_PASS_AUTH_COMPLETED, Boolean.TRUE);
                session.removeAttribute(TWO_PASS_AUTH_PENDING);
                session.removeAttribute(TWO_PASS_AUTH_USERNAME);
                session.removeAttribute(TWO_PASS_AUTH_METHOD);
                
                session.setMaxInactiveInterval(8 * 60 * 60);
                
                // LOGGER.log(Level.INFO, "TwoPass 완료 플래그 설정됨: " + session.getAttribute(TWO_FACTOR_AUTH_COMPLETED));
                // LOGGER.log(Level.INFO, "세션 유지 시간: " + session.getMaxInactiveInterval() + "초");
                
                String redirectUrl = request.getParameter("returnUrl");
                if (redirectUrl == null || redirectUrl.trim().isEmpty()) {
                    redirectUrl = Jenkins.get().getRootUrl();
                }
                
                // LOGGER.log(Level.INFO, "리다이렉트: " + redirectUrl);
                response.sendRedirect(redirectUrl);
                return;
            } else {
                request.setAttribute("errorMessage", "Invalid OTP code. Please try again.");
            }
        } else if ("sendEmail".equals(action) && "email".equals(method)) {
            try {
                sendEmailOTP(username);
                request.setAttribute("successMessage", "New OTP code sent to your email.");
            } catch (IllegalStateException e) {
                // SMTP 설정 오류 등 처리
                String errorMsg = e.getMessage();
                if (errorMsg != null && errorMsg.contains("SMTP")) {
                    request.setAttribute("errorMessage", 
                        "SMTP 서버가 설정되어 있지 않습니다. Jenkins 관리자에게 문의하세요.<br>" +
                        "<small>설정 위치: Jenkins 관리 > System > E-mail Notification</small>");
                } else {
                    request.setAttribute("errorMessage", "이메일 OTP 발송 실패: " + errorMsg);
                }
                LOGGER.log(Level.WARNING, "Failed to send Email OTP for user: " + username, e);
            } catch (Exception e) {
                // 기타 예외 처리
                request.setAttribute("errorMessage", "이메일 OTP 발송 중 오류가 발생했습니다. Jenkins 관리자에게 문의하세요.");
                LOGGER.log(Level.SEVERE, "Unexpected error while sending Email OTP for user: " + username, e);
            }
        } else if ("setupMobile".equals(action) && "mobile".equals(method)) {
            setupMobileOTP(request, username);
        }
        
        showTwoPassAuthPage(request, response, session, config);
    }
    
    private boolean verifyOTPCode(String username, String method, String otpCode, HttpSession session) {
        // LOGGER.log(Level.INFO, "=== OTP Code Verification Start ===");
        // LOGGER.log(Level.INFO, "Username: " + username + ", Method: " + method + ", Code: " + otpCode);
        
        if (otpCode == null || otpCode.trim().isEmpty()) {
            LOGGER.log(Level.WARNING, "OTP Code is empty");
            return false;
        }
        
        OTPService otpService = OTPService.getInstance();
        boolean result = false;
        
        if ("email".equals(method)) {
            result = otpService.verifyEmailOTP(username, otpCode.trim());
            // LOGGER.log(Level.INFO, "Email OTP Validation Result: " + result);
        } else if ("mobile".equals(method)) {
            // 세션에 임시 secret이 있으면 먼저 확인
            String tempSecret = session != null ? (String) session.getAttribute("tempMobileSecret_" + username) : null;
            if (tempSecret != null) {
                // 임시 secret으로 검증 시도
                result = otpService.verifyMobileOTPWithSecret(username, otpCode.trim(), tempSecret);
                if (result) {
                    // 검증 성공 시 영구 저장
                    otpService.saveMobileSecretPermanently(username, tempSecret);
                    // 세션에서 임시 secret 제거
                    session.removeAttribute("tempMobileSecret_" + username);
                    // LOGGER.log(Level.INFO, "Mobile OTP 검증 성공 및 Secret 영구 저장: " + username);
                }
            } else {
                // 영구 저장된 secret으로 검증
            result = otpService.verifyMobileOTP(username, otpCode.trim());
            }
            // LOGGER.log(Level.INFO, "Mobile OTP Validation Result: " + result);
        } else {
            LOGGER.log(Level.WARNING, "Unknown OTP Method: " + method);
        }
        
        // if (!result) {
        //     LOGGER.log(Level.WARNING, "OTP Validation Failed - Username: " + username + ", Method: " + method);
        // } else {
        //     LOGGER.log(Level.INFO, "OTP Validation Success - Username: " + username + ", Method: " + method);
        // }
        
        return result;
    }
    
    private void sendEmailOTP(String username) {
        OTPService otpService = OTPService.getInstance();
        EmailOTPService emailService = EmailOTPService.getInstance();
        
        String otpCode = otpService.generateEmailOTP(username);
        emailService.sendOTPByEmail(username, otpCode);
    }
    
    private void setupMobileOTP(HttpServletRequest request, String username) {
        OTPService otpService = OTPService.getInstance();
        QRCodeService qrService = QRCodeService.getInstance();
        HttpSession session = request.getSession(true);
        
        // 세션에 임시 secret이 있으면 재사용, 없으면 새로 생성
        String secret = (String) session.getAttribute("tempMobileSecret_" + username);
        if (secret == null) {
            secret = otpService.generateMobileSecretTemporary(username);
            if (secret != null) {
                session.setAttribute("tempMobileSecret_" + username, secret);
            }
        }
        
        if (secret != null) {
            String qrCodeDataUri = qrService.generateTOTPQRCodeDataUri(username, secret);
        request.setAttribute("mobileSecret", secret);
        request.setAttribute("qrCodeDataUri", qrCodeDataUri);
        }
    }
    
    private void showTwoPassAuthPage(HttpServletRequest request, HttpServletResponse response, 
                                        HttpSession session, TwoPassAuthGlobalConfiguration config) 
            throws IOException, ServletException {
        
        String username = (String) session.getAttribute(TWO_PASS_AUTH_USERNAME);
        String sessionMethod = (String) session.getAttribute(TWO_PASS_AUTH_METHOD);
        
        // 현재 글로벌 설정의 OTP 방법 가져오기
        String currentGlobalMethod = config.getOtpMethod();
        if (currentGlobalMethod == null || currentGlobalMethod.trim().isEmpty()) {
            currentGlobalMethod = "email";
        }
        
        // 라이선스 만료 시 Mobile OTP를 Email OTP로 자동 전환
        if ("mobile".equals(currentGlobalMethod) && !config.isPremiumFeaturesEnabled()) {
            currentGlobalMethod = "email";
        }
        
        // 세션에 저장된 method와 현재 글로벌 설정의 method가 다르면 현재 글로벌 설정 사용
        String method = currentGlobalMethod;
        if (!currentGlobalMethod.equals(sessionMethod)) {
            // LOGGER.log(Level.INFO, "글로벌 설정이 변경되어 OTP 방법을 업데이트합니다. 사용자: " + username + 
            //     ", 세션 방법: " + sessionMethod + " -> 현재 글로벌 방법: " + currentGlobalMethod);
            session.setAttribute(TWO_PASS_AUTH_METHOD, currentGlobalMethod);
            method = currentGlobalMethod;
        }
        
        // LOGGER.log(Level.WARNING, "=== Showing TwoPass page for user: " + username + ", method: " + method + " ===");
        
        String requestUrl = getFullRequestUrl(request);
        session.setAttribute("originalRequestUrl", requestUrl);
        
        request.setAttribute("username", username);
        request.setAttribute("method", method);
        request.setAttribute("config", config);
        request.setAttribute("requestUrl", requestUrl);
        
        if ("email".equals(method)) {
            OTPService otpService = OTPService.getInstance();
            if (!otpService.hasValidEmailOTP(username)) {
                try {
                    sendEmailOTP(username);
                    request.setAttribute("emailSent", true);
                } catch (IllegalStateException e) {
                    // SMTP 설정 오류 등 처리
                    String errorMsg = e.getMessage();
                    if (errorMsg != null && errorMsg.contains("SMTP")) {
                        request.setAttribute("errorMessage", 
                            "SMTP 서버가 설정되어 있지 않습니다. Jenkins 관리자에게 문의하세요.<br>" +
                            "<small>설정 위치: Jenkins 관리 > System > E-mail Notification</small>");
                    } else {
                        request.setAttribute("errorMessage", "이메일 OTP 발송 실패: " + errorMsg);
                    }
                    LOGGER.log(Level.WARNING, "Failed to send Email OTP for user: " + username, e);
                } catch (Exception e) {
                    // 기타 예외 처리
                    request.setAttribute("errorMessage", "이메일 OTP 발송 중 오류가 발생했습니다. Jenkins 관리자에게 문의하세요.");
                    LOGGER.log(Level.SEVERE, "Unexpected error while sending Email OTP for user: " + username, e);
                }
            }
            
            long remainingTime = otpService.getEmailOTPRemainingTime(username);
            request.setAttribute("remainingTime", remainingTime);
        }
        
        if ("mobile".equals(method)) {
            OTPService otpService = OTPService.getInstance();
            String userStatus = config.getUserTwoPassStatus(username);
            
            // 영구 저장된 Mobile Secret이 있는지 확인
            boolean hasPermanentSecret = otpService.hasMobileSecret(username);
            
            // 영구 저장된 secret이 있으면 세션의 임시 secret 제거 (이미 등록 완료된 상태)
            if (hasPermanentSecret) {
                session.removeAttribute("tempMobileSecret_" + username);
            }
            
            // 글로벌 설정이 Mobile OTP로 변경되었거나, Reset 상태이거나, Mobile Secret이 없으면 QR 코드 표시
            if ("Reset".equals(userStatus) || !hasPermanentSecret) {
                setupMobileOTP(request, username);
                request.setAttribute("isFirstTimeSetup", true);
                if ("Reset".equals(userStatus)) {
                    request.setAttribute("isReset", true);
                    // LOGGER.log(Level.WARNING, "=== Generated QR code for Reset user: " + username + " ===");
                }
                // else {
                //     LOGGER.log(Level.INFO, "글로벌 설정 변경 또는 Mobile Secret 없음으로 인해 QR 코드 생성: " + username);
                // }
            }
        }
        
        response.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
        response.setHeader("Pragma", "no-cache");
        response.setHeader("Expires", "0");
        
        response.setContentType("text/html; charset=UTF-8");
        PrintWriter out = response.getWriter();
        
        String html = generateTwoPassAuthPage(request);
        out.print(html);
        out.flush();
    }
    
    private String getFullRequestUrl(HttpServletRequest request) {
        StringBuffer requestURL = request.getRequestURL();
        String queryString = request.getQueryString();
        
        if (queryString == null) {
            return requestURL.toString();
        } else {
            return requestURL.append('?').append(queryString).toString();
        }
    }
    
    private String generateTwoPassAuthPage(HttpServletRequest request) {
        String username = (String) request.getAttribute("username");
        String method = (String) request.getAttribute("method");
        String errorMessage = (String) request.getAttribute("errorMessage");
        String successMessage = (String) request.getAttribute("successMessage");
        Boolean emailSent = (Boolean) request.getAttribute("emailSent");
        Boolean isFirstTimeSetup = (Boolean) request.getAttribute("isFirstTimeSetup");
        Boolean isReset = (Boolean) request.getAttribute("isReset");
        Long remainingTime = (Long) request.getAttribute("remainingTime");
        String qrCodeDataUri = (String) request.getAttribute("qrCodeDataUri");
        
        String crumbFieldName = null;
        String crumbValue = null;
        try {
            CrumbIssuer crumbIssuer = Jenkins.get().getCrumbIssuer();
            if (crumbIssuer != null) {
                crumbFieldName = "Jenkins-Crumb";
                crumbValue = crumbIssuer.getCrumb(request);
                // LOGGER.log(Level.INFO, "Generated CSRF crumb: " + crumbFieldName + "=" + crumbValue);
            }
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to generate CSRF crumb", e);
        }
        
        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html>");
        html.append("<html><head>");
        html.append("<title>Jenkins - TwoPass</title>");
        html.append("<meta charset='UTF-8'>");
        html.append("<meta name='viewport' content='width=device-width, initial-scale=1'>");
        html.append("<link rel='stylesheet' href='/static/style.css'>");
        html.append("<style>");
        html.append("body { font-family: 'Segoe UI', Arial, sans-serif; background-color: #f5f5f5; margin: 0; padding: 20px; }");
        html.append(".container { max-width: 500px; margin: 50px auto; background: white; border-radius: 8px; padding: 30px; box-shadow: 0 2px 10px rgba(0,0,0,0.1); }");
        html.append(".header { text-align: center; margin-bottom: 30px; }");
        html.append(".header h1 { color: #333; margin-bottom: 10px; }");
        html.append(".header p { color: #666; }");
        html.append(".form-group { margin-bottom: 20px; }");
        html.append(".form-group label { display: block; margin-bottom: 8px; font-weight: bold; color: #333; }");
        html.append(".form-group input { width: 100%; padding: 12px; border: 2px solid #ddd; border-radius: 4px; font-size: 16px; box-sizing: border-box; }");
        html.append(".form-group input:focus { border-color: #007cba; outline: none; }");
        html.append(".btn { background-color: #007cba; color: white; padding: 12px 24px; border: none; border-radius: 4px; cursor: pointer; font-size: 16px; width: 100%; }");
        html.append(".btn:hover { background-color: #005a82; }");
        html.append(".btn-secondary { background-color: #6c757d; margin-top: 10px; }");
        html.append(".btn-secondary:hover { background-color: #5a6268; }");
        html.append(".alert { padding: 12px; border-radius: 4px; margin-bottom: 20px; }");
        html.append(".alert-success { background-color: #d4edda; border: 1px solid #c3e6cb; color: #155724; }");
        html.append(".alert-error { background-color: #f8d7da; border: 1px solid #f5c6cb; color: #721c24; }");
        html.append(".qr-code { text-align: center; margin: 20px 0; }");
        html.append(".qr-code img { border: 2px solid #ddd; border-radius: 4px; }");
        html.append(".timer { text-align: center; color: #666; font-size: 14px; }");
        html.append("</style>");
        html.append("</head><body>");
        
        html.append("<div class='container'>");
        html.append("<div class='header'>");
        html.append("<h1>TwoPass 2FA</h1>");
        html.append("<p>Welcome back, <strong>").append(username).append("</strong></p>");
        html.append("</div>");
        
        if (errorMessage != null) {
            html.append("<div class='alert alert-error'>").append(errorMessage).append("</div>");
        }
        if (successMessage != null) {
            html.append("<div class='alert alert-success'>").append(successMessage).append("</div>");
        }
        
        String currentUrl = request.getRequestURL().toString();
        html.append("<form method='post' action='").append(currentUrl).append("'>");
        html.append("<input type='hidden' name='action' value='verify'>");
        
        String returnUrl = (String) request.getAttribute("requestUrl");
        if (returnUrl == null) {
            returnUrl = request.getRequestURL().toString();
        }
        html.append("<input type='hidden' name='returnUrl' value='").append(returnUrl).append("'>");
        
        if (crumbFieldName != null && crumbValue != null) {
            html.append("<input type='hidden' name='").append(crumbFieldName).append("' value='").append(crumbValue).append("'>");
        }
        
        if ("email".equals(method)) {
            html.append("<h3>Email OTP Verification</h3>");
            
            if (Boolean.TRUE.equals(emailSent)) {
                html.append("<div class='alert alert-success'>OTP code sent to your registered email address.</div>");
            }
            
            html.append("<div class='form-group'>");
            html.append("<label for='otpCode'>Enter OTP Code from Email:</label>");
            html.append("<input type='text' id='otpCode' name='otpCode' maxlength='6' pattern='[0-9]{6}' required placeholder='000000' autocomplete='off'>");
            html.append("</div>");
            
            if (remainingTime != null && remainingTime > 0) {
                html.append("<div class='timer'>Code expires in: <span id='countdown'>").append(remainingTime / 1000).append("</span> seconds</div>");
            }
            
            html.append("<button type='submit' class='btn'>Verify OTP</button>");
            html.append("</form>");
            
            html.append("<form method='post' action='").append(currentUrl).append("' style='margin-top: 10px;'>");
            html.append("<input type='hidden' name='action' value='sendEmail'>");
            
            if (crumbFieldName != null && crumbValue != null) {
                html.append("<input type='hidden' name='").append(crumbFieldName).append("' value='").append(crumbValue).append("'>");
            }
            
            html.append("<button type='submit' class='btn btn-secondary'>Resend Email OTP</button>");
            html.append("</form>");
            
        } else if ("mobile".equals(method)) {
            html.append("<h3>Mobile OTP Verification</h3>");
            
            if (Boolean.TRUE.equals(isFirstTimeSetup)) {
                if (Boolean.TRUE.equals(isReset)) {
                    html.append("<div class='alert alert-success'>Mobile OTP has been reset. Please scan the new QR code with Google Authenticator or compatible TOTP app.</div>");
                } else {
                    html.append("<div class='alert alert-success'>Please scan the QR code with Google Authenticator or compatible TOTP app.</div>");
                }
                
                if (qrCodeDataUri != null) {
                    html.append("<div class='qr-code'>");
                    html.append("<img src='").append(qrCodeDataUri).append("' alt='QR Code for Google Authenticator' width='200' height='200'>");
                    html.append("</div>");
                }
                
                if (Boolean.TRUE.equals(isReset)) {
                    html.append("<p>Your mobile OTP has been reset. Please remove the old entry from your authenticator app and scan this new QR code:</p>");
                } else {
                    html.append("<p>After scanning the QR code, enter the 6-digit code from your authenticator app:</p>");
                }
            } else {
                html.append("<p>Enter the 6-digit code from your authenticator app:</p>");
            }
            
            html.append("<div class='form-group'>");
            html.append("<label for='otpCode'>Enter TOTP Code:</label>");
            html.append("<input type='text' id='otpCode' name='otpCode' maxlength='6' pattern='[0-9]{6}' required placeholder='000000' autocomplete='off'>");
            html.append("</div>");
            
            html.append("<button type='submit' class='btn'>Verify TOTP</button>");
            html.append("</form>");
        }
        
        html.append("</div>");
        
        if ("email".equals(method) && remainingTime != null && remainingTime > 0) {
            html.append("<script>");
            html.append("var timeLeft = ").append(remainingTime / 1000).append(";");
            html.append("var countdown = setInterval(function() {");
            html.append("  document.getElementById('countdown').textContent = timeLeft;");
            html.append("  timeLeft--;");
            html.append("  if (timeLeft < 0) { clearInterval(countdown); document.getElementById('countdown').textContent = 'expired'; }");
            html.append("}, 1000);");
            html.append("</script>");
        }
        
        html.append("</body></html>");
        
        return html.toString();
    }
    
    @Override
    public void destroy() {
    }
    
    private static volatile boolean filterRegistered = false;
    
    @Initializer(after = InitMilestone.EXTENSIONS_AUGMENTED)
    public static void initEarly() {
        registerFilter("EXTENSIONS_AUGMENTED");
    }
    
    @Initializer(after = InitMilestone.JOB_LOADED)
    public static void initMain() {
        registerFilter("JOB_LOADED");
    }
    
    private static synchronized void registerFilter(String stage) {
        if (filterRegistered) {
            // LOGGER.log(Level.INFO, "TwoPass Filter already registered, skipping " + stage);
            return;
        }
        
        try {
            PluginServletFilter.addFilter(new TwoPassAuthFilter());
            filterRegistered = true;
            
            // LOGGER.log(Level.INFO, "=== TwoPass FILTER REGISTERED SUCCESSFULLY at " + stage + " ===");
            // LOGGER.log(Level.INFO, "=== Jenkins TwoPass Plugin is now ACTIVE ===");
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "=== FAILED TO REGISTER TwoPass FILTER at " + stage + " ===", e);
        }
    }
}