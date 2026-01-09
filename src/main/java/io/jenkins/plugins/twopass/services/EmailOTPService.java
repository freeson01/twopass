package io.jenkins.plugins.twopass.services;

import jenkins.model.Jenkins;
import hudson.model.User;
import hudson.tasks.Mailer;
import io.jenkins.plugins.twopass.TwoPassAuthGlobalConfiguration;

import jakarta.mail.*;
import jakarta.mail.internet.*;
import java.util.Properties;
import java.util.logging.Logger;
import java.util.logging.Level;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class EmailOTPService {
    
    private static final Logger LOGGER = Logger.getLogger(EmailOTPService.class.getName());
    private static EmailOTPService instance;
    
    private EmailOTPService() {
    }
    
    public static synchronized EmailOTPService getInstance() {
        if (instance == null) {
            instance = new EmailOTPService();
        }
        return instance;
    }
    
    public boolean sendOTPByEmail(String username, String otpCode) {
        
        TwoPassAuthGlobalConfiguration config = TwoPassAuthGlobalConfiguration.get();
        
        String toEmail;
        
        if (config.isPremiumFeaturesEnabled()) {
            // 유료 버전: 개별 사용자 이메일로 발송
            toEmail = getUserEmailAddress(username);
            
            if (toEmail == null || toEmail.trim().isEmpty()) {
                LOGGER.log(Level.WARNING, "Email address not found for user: " + username + 
                    ". Please configure email address in User Configuration.");
                return false;
            }
            
            // LOGGER.log(Level.INFO, "Sending OTP to individual user email: " + username + " -> " + toEmail);
        } else {
            // 무료 버전: 통합 이메일로 발송
            String freeVersionEmail = config.getFreeVersionEmailAddress();
            if (freeVersionEmail != null && !freeVersionEmail.trim().isEmpty()) {
                toEmail = freeVersionEmail.trim();
                // LOGGER.log(Level.INFO, "Sending OTP to unified email (free version): " + username + " -> " + toEmail);
            } else {
                // 통합 이메일이 설정되지 않은 경우 관리자 이메일 사용 (하위 호환성)
                toEmail = getAdminEmailAddress();
                // LOGGER.log(Level.WARNING, "Free version email address not configured, using admin email: " + username + " -> " + toEmail);
            }
            
            if (toEmail == null || toEmail.trim().isEmpty()) {
                LOGGER.log(Level.WARNING, "Email address not configured for free version. Please configure unified email address in Global Configuration.");
                return false;
            }
        }
        
        try {
            // Email Extension 플러그인이 설치되어 있는지 확인 (필수)
            try {
                Class.forName("hudson.plugins.emailext.ExtendedEmailPublisherDescriptor");
            } catch (ClassNotFoundException e) {
                String errorMsg = "Email Extension plugin is not installed. Please install the 'Email Extension' plugin to enable email functionality.";
                LOGGER.log(Level.SEVERE, errorMsg);
                throw new IllegalStateException(errorMsg);
            }
            
            // Email Extension은 Mailer 플러그인의 SMTP 설정을 사용
            Mailer.DescriptorImpl mailerDescriptor = Jenkins.get().getDescriptorByType(Mailer.DescriptorImpl.class);
            
            if (mailerDescriptor == null) {
                String errorMsg = "Mailer plugin is not configured. Please configure SMTP settings in Jenkins (Manage Jenkins -> Configure System -> Extended E-mail Notification).";
                LOGGER.log(Level.SEVERE, errorMsg);
                throw new IllegalStateException(errorMsg);
            }
            
            String smtpHost = mailerDescriptor.getSmtpHost();
            
            if (smtpHost == null || smtpHost.trim().isEmpty()) {
                String errorMsg = "SMTP server is not configured. Please configure SMTP settings in Jenkins (Manage Jenkins -> Configure System -> Extended E-mail Notification).";
                LOGGER.log(Level.SEVERE, errorMsg);
                throw new IllegalStateException(errorMsg);
            }
            
            String smtpPortStr = String.valueOf(mailerDescriptor.getSmtpPort());
            boolean useSsl = mailerDescriptor.getUseSsl();
            
            String currentTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
                
            String htmlContent = String.format(
                "<html><body>" +
                "<p>안녕하세요 <strong>%s</strong>님,</p>" +
                "<p>Jenkins 로그인을 위한 OTP 코드입니다 (유효시간: 5분) ::</p>" +
                "<div style='background-color: #f8f9fa; padding: 20px; border-radius: 8px; text-align: center; margin: 20px 0;'>" +
                "<h1 style='color: #007cba; font-family: monospace; font-size: 32px; margin: 0;'>%s</h1>" +
                "</div>" +
                "<hr style='margin: 20px 0; border: none; border-top: 1px solid #eee;'>" +
                "<p style='color: #666; font-size: 12px;'>" +
                "발송 시간: %s<br>" +
                "본 메일은 자동생성 메일로 Jenkins TwoPass Plugin에서 발송되었습니다." +
                "</p>" +
                "</body></html>",
                username, otpCode, currentTime
            );
            
            Properties props = new Properties();
            props.put("mail.smtp.host", smtpHost);
            props.put("mail.smtp.port", smtpPortStr);
            props.put("mail.smtp.starttls.enable", "true");
            
            if (useSsl) {
                props.put("mail.smtp.ssl.enable", "true");
            }
            
            // SMTP 인증 정보 가져오기
            String smtpUsername = null;
            String smtpPassword = null;
            
            try {
                // Mailer.DescriptorImpl에서 사용자명과 비밀번호 가져오기 (리플렉션 사용)
                // 여러 가능한 메서드 이름 시도
                String[] usernameMethods = {"getSmtpAuthUsername", "getSmtpAuthUserName", "getSmtpUser", "getSmtpAuthUser"};
                String[] passwordMethods = {"getSmtpAuthPassword", "getSmtpPassword", "getSmtpAuthPwd"};
                
                for (String methodName : usernameMethods) {
                    try {
                        java.lang.reflect.Method method = mailerDescriptor.getClass().getMethod(methodName);
                        Object result = method.invoke(mailerDescriptor);
                        if (result != null) {
                            smtpUsername = result.toString();
                            // LOGGER.log(Level.INFO, "Found SMTP username using method: " + methodName);
                            break;
                        }
                    } catch (NoSuchMethodException e) {
                        // 다음 메서드 시도
                        continue;
                    } catch (Exception e) {
                        LOGGER.log(Level.FINE, "Error calling " + methodName + ": " + e.getMessage());
                    }
                }
                
                for (String methodName : passwordMethods) {
                    try {
                        java.lang.reflect.Method method = mailerDescriptor.getClass().getMethod(methodName);
                        Object result = method.invoke(mailerDescriptor);
                        if (result != null) {
                            smtpPassword = result.toString();
                            // LOGGER.log(Level.INFO, "Found SMTP password using method: " + methodName);
                            break;
                        }
                    } catch (NoSuchMethodException e) {
                        // 다음 메서드 시도
                        continue;
                    } catch (Exception e) {
                        LOGGER.log(Level.FINE, "Error calling " + methodName + ": " + e.getMessage());
                    }
                }
                
                // 로그 출력 (디버깅용)
                // if (smtpUsername != null && !smtpUsername.trim().isEmpty()) {
                //     LOGGER.log(Level.INFO, "SMTP username found: " + smtpUsername);
                // } else {
                //     LOGGER.log(Level.WARNING, "SMTP username not found");
                // }
                
                // if (smtpPassword != null && !smtpPassword.trim().isEmpty()) {
                //     LOGGER.log(Level.INFO, "SMTP password found (length: " + smtpPassword.length() + ")");
                // } else {
                //     LOGGER.log(Level.WARNING, "SMTP password not found");
                // }
                
            } catch (Exception e) {
                LOGGER.log(Level.WARNING, "Could not get SMTP auth info via reflection: " + e.getMessage());
            }
            
            // System Property에서도 시도
            if ((smtpUsername == null || smtpUsername.trim().isEmpty()) && System.getProperty("mail.smtp.user") != null) {
                smtpUsername = System.getProperty("mail.smtp.user");
                // LOGGER.log(Level.INFO, "SMTP username from system property: " + smtpUsername);
            }
            if ((smtpPassword == null || smtpPassword.trim().isEmpty()) && System.getProperty("mail.smtp.password") != null) {
                smtpPassword = System.getProperty("mail.smtp.password");
                // LOGGER.log(Level.INFO, "SMTP password from system property");
            }
            
            final String finalSmtpUsername = smtpUsername;
            final String finalSmtpPassword = smtpPassword;
            
            Session session;
            if (finalSmtpUsername != null && finalSmtpPassword != null && 
                !finalSmtpUsername.trim().isEmpty() && !finalSmtpPassword.trim().isEmpty()) {
                props.put("mail.smtp.auth", "true");
                session = Session.getInstance(props, new Authenticator() {
                    @Override
                    protected PasswordAuthentication getPasswordAuthentication() {
                        return new PasswordAuthentication(finalSmtpUsername, finalSmtpPassword);
                    }
                });
            } else {
                props.put("mail.smtp.auth", "false");
                session = Session.getInstance(props);
            }
            
            Message message = new MimeMessage(session);
            
            // From 주소는 SMTP 인증 사용자와 동일하게 설정 (스팸 필터 방지)
            String fromEmail = (finalSmtpUsername != null && !finalSmtpUsername.trim().isEmpty()) 
                ? finalSmtpUsername.trim() 
                : getAdminEmailAddress();
            message.setFrom(new InternetAddress(fromEmail));
            message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(toEmail));
            message.setSubject("Email OTP for Jenkins TwoPass is "+otpCode);
            message.setContent(htmlContent, "text/html; charset=utf-8");
            
            Transport.send(message);
            
            // LOGGER.log(Level.INFO, "OTP email sent successfully to user: " + username);
            return true;
            
        } catch (IllegalStateException e) {
            // 이미 로그를 기록했으므로 다시 throw
            throw e;
        } catch (Exception e) {
            // LOGGER.log(Level.SEVERE, "Failed to send OTP email to user: " + username, e);
            return false;
        }
    }
    
    public boolean isEmailConfigurationValid() {
        try {
            // Email Extension 플러그인이 설치되어 있는지 확인
            try {
                Class.forName("hudson.plugins.emailext.ExtendedEmailPublisherDescriptor");
            } catch (ClassNotFoundException e) {
                LOGGER.log(Level.WARNING, "Email Extension plugin is not installed");
                return false;
            }
            
            // Email Extension은 Mailer 플러그인의 SMTP 설정을 사용
            Mailer.DescriptorImpl mailerDescriptor = Jenkins.get().getDescriptorByType(Mailer.DescriptorImpl.class);
            
            if (mailerDescriptor == null) {
                LOGGER.log(Level.WARNING, "Mailer plugin is not configured");
                return false;
            }
            
            String smtpHost = mailerDescriptor.getSmtpHost();
            String adminAddress = getAdminEmailAddress();
            
            boolean isValid = smtpHost != null && !smtpHost.trim().isEmpty() &&
                                adminAddress != null && !adminAddress.trim().isEmpty();

            if (!isValid) {
                LOGGER.log(Level.WARNING, "Email configuration invalid - SMTP Host: " + smtpHost + 
                            ", Admin Email: " + adminAddress);
            }
            
            return isValid;

        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Error checking email configuration", e);
            return false;
        }
    }
    
    public boolean isUserEmailConfigurationValid(String username) {
        if (!isEmailConfigurationValid()) {
            return false;
        }
        
        String userEmail = getUserEmailAddress(username);
        return userEmail != null && !userEmail.trim().isEmpty();
    }
    
    public boolean sendTestEmail(String toEmail) {
        try {
            // Email Extension 플러그인이 설치되어 있는지 확인 (필수)
            try {
                Class.forName("hudson.plugins.emailext.ExtendedEmailPublisherDescriptor");
            } catch (ClassNotFoundException e) {
                String errorMsg = "Email Extension plugin is not installed. Please install the 'Email Extension' plugin.";
                LOGGER.log(Level.SEVERE, errorMsg);
                throw new IllegalStateException(errorMsg);
            }
            
            // Email Extension은 Mailer 플러그인의 SMTP 설정을 사용
            Mailer.DescriptorImpl mailerDescriptor = Jenkins.get().getDescriptorByType(Mailer.DescriptorImpl.class);
            
            if (mailerDescriptor == null) {
                String errorMsg = "Mailer plugin is not configured. Please configure SMTP settings in Jenkins.";
                LOGGER.log(Level.SEVERE, errorMsg);
                throw new IllegalStateException(errorMsg);
            }
            
            String smtpHost = mailerDescriptor.getSmtpHost();
            
            if (smtpHost == null || smtpHost.trim().isEmpty()) {
                String errorMsg = "SMTP server is not configured. Please configure SMTP settings in Jenkins.";
                LOGGER.log(Level.SEVERE, errorMsg);
                throw new IllegalStateException(errorMsg);
            }
            
            String smtpPortStr = String.valueOf(mailerDescriptor.getSmtpPort());
            boolean useSsl = mailerDescriptor.getUseSsl();
            
            Properties props = new Properties();
            props.put("mail.smtp.host", smtpHost);
            props.put("mail.smtp.port", smtpPortStr);
            props.put("mail.smtp.starttls.enable", "true");
            
            if (useSsl) {
                props.put("mail.smtp.ssl.enable", "true");
            }
            
            // SMTP 인증 정보 가져오기
            String smtpUsername = null;
            String smtpPassword = null;
            
            try {
                // Mailer.DescriptorImpl에서 사용자명과 비밀번호 가져오기 (리플렉션 사용)
                // 여러 가능한 메서드 이름 시도
                String[] usernameMethods = {"getSmtpAuthUsername", "getSmtpAuthUserName", "getSmtpUser", "getSmtpAuthUser"};
                String[] passwordMethods = {"getSmtpAuthPassword", "getSmtpPassword", "getSmtpAuthPwd"};
                
                for (String methodName : usernameMethods) {
                    try {
                        java.lang.reflect.Method method = mailerDescriptor.getClass().getMethod(methodName);
                        Object result = method.invoke(mailerDescriptor);
                        if (result != null) {
                            smtpUsername = result.toString();
                            // LOGGER.log(Level.INFO, "Found SMTP username using method: " + methodName);
                            break;
                        }
                    } catch (NoSuchMethodException e) {
                        // 다음 메서드 시도
                        continue;
                    } catch (Exception e) {
                        LOGGER.log(Level.FINE, "Error calling " + methodName + ": " + e.getMessage());
                    }
                }
                
                for (String methodName : passwordMethods) {
                    try {
                        java.lang.reflect.Method method = mailerDescriptor.getClass().getMethod(methodName);
                        Object result = method.invoke(mailerDescriptor);
                        if (result != null) {
                            smtpPassword = result.toString();
                            // LOGGER.log(Level.INFO, "Found SMTP password using method: " + methodName);
                            break;
                        }
                    } catch (NoSuchMethodException e) {
                        // 다음 메서드 시도
                        continue;
                    } catch (Exception e) {
                        LOGGER.log(Level.FINE, "Error calling " + methodName + ": " + e.getMessage());
                    }
                }
                
                // 로그 출력 (디버깅용)
                // if (smtpUsername != null && !smtpUsername.trim().isEmpty()) {
                //     LOGGER.log(Level.INFO, "SMTP username found: " + smtpUsername);
                // } else {
                //     LOGGER.log(Level.WARNING, "SMTP username not found");
                // }
                
                // if (smtpPassword != null && !smtpPassword.trim().isEmpty()) {
                //     LOGGER.log(Level.INFO, "SMTP password found (length: " + smtpPassword.length() + ")");
                // } else {
                //     LOGGER.log(Level.WARNING, "SMTP password not found");
                // }
                
            } catch (Exception e) {
                LOGGER.log(Level.WARNING, "Could not get SMTP auth info via reflection: " + e.getMessage());
            }
            
            // System Property에서도 시도
            if ((smtpUsername == null || smtpUsername.trim().isEmpty()) && System.getProperty("mail.smtp.user") != null) {
                smtpUsername = System.getProperty("mail.smtp.user");
                // LOGGER.log(Level.INFO, "SMTP username from system property: " + smtpUsername);
            }
            if ((smtpPassword == null || smtpPassword.trim().isEmpty()) && System.getProperty("mail.smtp.password") != null) {
                smtpPassword = System.getProperty("mail.smtp.password");
                // LOGGER.log(Level.INFO, "SMTP password from system property");
            }
            
            final String finalSmtpUsername = smtpUsername;
            final String finalSmtpPassword = smtpPassword;
            
            Session session;
            if (finalSmtpUsername != null && finalSmtpPassword != null && 
                !finalSmtpUsername.trim().isEmpty() && !finalSmtpPassword.trim().isEmpty()) {
                props.put("mail.smtp.auth", "true");
                session = Session.getInstance(props, new Authenticator() {
                    @Override
                    protected PasswordAuthentication getPasswordAuthentication() {
                        return new PasswordAuthentication(finalSmtpUsername, finalSmtpPassword);
                    }
                });
            } else {
                props.put("mail.smtp.auth", "false");
                session = Session.getInstance(props);
            }
            
            Message message = new MimeMessage(session);
            
            // From 주소는 SMTP 인증 사용자와 동일하게 설정 (스팸 필터 방지)
            String fromEmail = (finalSmtpUsername != null && !finalSmtpUsername.trim().isEmpty()) 
                ? finalSmtpUsername.trim() 
                : getAdminEmailAddress();
            message.setFrom(new InternetAddress(fromEmail));
            message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(toEmail));
            message.setSubject("Jenkins TwoPass - Test Email");
            message.setText("This is a test email for Jenkins TwoPass configuration.");
            
            Transport.send(message);
            
            return true;
            
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to send test email", e);
            return false;
        }
    }
    
    private String getUserEmailAddress(String username) {
        try {
            User user = User.getById(username, false);
            if (user != null) {
                Mailer.UserProperty mailProperty = user.getProperty(Mailer.UserProperty.class);
                if (mailProperty != null) {
                    String emailAddress = mailProperty.getAddress();
                    if (emailAddress != null && !emailAddress.trim().isEmpty()) {
                        // LOGGER.log(Level.INFO, "Found email for user " + username + ": " + emailAddress);
                        return emailAddress.trim();
                    }
                }
            }
            
            LOGGER.log(Level.WARNING, "No email address found for user: " + username);
            return null;
            
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Error getting email address for user: " + username, e);
            return null;
        }
    }
    
    private String getAdminEmailAddress() {
        String adminEmail = System.getProperty("hudson.tasks.Mailer.adminAddress");
        
        if (adminEmail != null && !adminEmail.trim().isEmpty()) {
            return adminEmail.trim();
        }
        
        Jenkins jenkins = Jenkins.get();
        if (jenkins != null) {
            String jenkinsUrl = jenkins.getRootUrl();
            if (jenkinsUrl != null) {
                try {
                    java.net.URL url = new java.net.URL(jenkinsUrl);
                    String domain = url.getHost();
                    if (domain != null && !domain.isEmpty()) {
                        return "jenkins-admin@" + domain;
                    }
                } catch (Exception e) {
                    LOGGER.log(Level.WARNING, "Failed to extract domain from Jenkins URL", e);
                }
            }
        }
        
        return "jenkins-admin@localhost";
    }
}



