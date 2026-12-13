
package com.example.demo;

import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpServletRequest;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/user-auth")
public class UserAuthController {

    private static final String USER_OTP_PREFIX = "streamvault-user:";

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final OtpService otpService;
    private final EmailOtpService emailOtpService;
    private final UserRepository userRepository;
    private final String adminEmail;

    public UserAuthController(
            OtpService otpService,
            EmailOtpService emailOtpService,
            UserRepository userRepository,
            @Value("${app.admin.email}") String adminEmail) {

        this.otpService = otpService;
        this.emailOtpService = emailOtpService;
        this.userRepository = userRepository;
        this.adminEmail = adminEmail.trim().toLowerCase();
    }

    // REQUEST EMAIL OTP
    @PostMapping("/request-email-otp")
    public ResponseEntity<Map<String, String>> requestEmailOtp(
            @RequestBody Map<String, String> request) {

        String email = normalizeEmail(request.get("email"));

        if (!validEmail(email)) {
            return ResponseEntity.badRequest().body(
                    Map.of("message", "Enter a valid email address.")
            );
        }

        // Administrator must use the separate admin login.
        if (email.equals(adminEmail)) {
            return ResponseEntity.status(403).body(
                    Map.of(
                            "message",
                            "Use the separate administrator sign-in."
                    )
            );
        }

        String otp = otpService.generateOtp(USER_OTP_PREFIX + email);

        try {
            emailOtpService.sendOtp(email, otp);

        } catch (Exception exception) {

            otpService.invalidateOtp(USER_OTP_PREFIX + email);

            System.err.println(
                    "USER OTP EMAIL ERROR: " + exception.getMessage()
            );

            return ResponseEntity.internalServerError().body(
                    Map.of(
                            "message",
                            "Unable to send OTP. Check email configuration."
                    )
            );
        }

        return ResponseEntity.ok(
                Map.of(
                        "message",
                        "If eligible, a sign-in code has been sent to your email."
                )
        );
    }

    // VERIFY EMAIL OTP
    @PostMapping("/verify-email-otp")
    public ResponseEntity<Map<String, String>> verifyEmailOtp(
            @RequestBody Map<String, String> request,
            HttpSession session,
            HttpServletRequest servletRequest) {

        String email = normalizeEmail(request.get("email"));
        String code = request.get("otp");

        // Phone number is no longer required.
        if (!validEmail(email)
                || code == null
                || !code.matches("\\d{6}")) {

            return ResponseEntity.badRequest().body(
                    Map.of(
                            "message",
                            "Enter a valid email and six-digit code."
                    )
            );
        }

        // Prevent administrator login through user authentication.
        if (email.equals(adminEmail)) {
            return ResponseEntity.status(403).body(
                    Map.of(
                            "message",
                            "Use the separate administrator sign-in."
                    )
            );
        }

        // Verify the email OTP.
        if (!otpService.verifyOtp(USER_OTP_PREFIX + email, code)) {
            return ResponseEntity.status(401).body(
                    Map.of(
                            "message",
                            "Invalid or expired verification code."
                    )
            );
        }

        // Find an existing account or create a new account.
        UserAccount account =
                userRepository.findByEmailIgnoreCase(email).orElse(null);

        if (account == null) {

            // New accounts do not need a phone number.
            account = new UserAccount(email, "");

        } else {

            // Preserve any existing phone number.
            account.setUpdatedAt(Instant.now());
        }

        account.setEmail(email);

        account = userRepository.save(account);

        // Prevent session fixation after successful authentication.
        servletRequest.changeSessionId();

        // Remove administrator information from this session.
        session.removeAttribute("STREAMVAULT_ADMIN");
        session.removeAttribute("STREAMVAULT_ADMIN_EMAIL");

        var authentication =
                new UsernamePasswordAuthenticationToken(
                        email,
                        null,
                        List.of(
                                new SimpleGrantedAuthority("ROLE_USER")
                        )
                );

        SecurityContext context =
                SecurityContextHolder.createEmptyContext();

        context.setAuthentication(authentication);

        SecurityContextHolder.setContext(context);

        // Save authentication in the HTTP session.
        session.setAttribute(
                HttpSessionSecurityContextRepository
                        .SPRING_SECURITY_CONTEXT_KEY,
                context
        );

        session.setAttribute("STREAMVAULT_USER", true);
        session.setAttribute("STREAMVAULT_USER_ID", account.getId());
        session.setAttribute("STREAMVAULT_USER_EMAIL", account.getEmail());

        // Retain this session attribute for compatibility.
        session.setAttribute(
                "STREAMVAULT_USER_PHONE",
                account.getPhoneNumber() == null
                        ? ""
                        : account.getPhoneNumber()
        );

        return ResponseEntity.ok(
                Map.of("message", "Sign-in successful.")
        );
    }

    // CHECK USER LOGIN STATUS
    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> status(
            HttpSession session) {

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        boolean hasUserRole =
                authentication != null
                && authentication.isAuthenticated()
                && authentication.getAuthorities().stream().anyMatch(
                        authority ->
                                "ROLE_USER".equals(authority.getAuthority())
                );

        boolean isUser =
                hasUserRole
                && Boolean.TRUE.equals(
                        session.getAttribute("STREAMVAULT_USER")
                );

        String email = isUser
                ? (String) session.getAttribute("STREAMVAULT_USER_EMAIL")
                : "";

        String phone = isUser
                ? (String) session.getAttribute("STREAMVAULT_USER_PHONE")
                : "";

        return ResponseEntity.ok(
                Map.of(
                        "isUser", isUser,
                        "email", email == null ? "" : email,
                        "phoneNumber", phone == null ? "" : phone
                )
        );
    }

    // USER LOGOUT
    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(
            HttpSession session) {

        session.invalidate();
        SecurityContextHolder.clearContext();

        return ResponseEntity.ok(
                Map.of("message", "Logged out.")
        );
    }

    // EMAIL NORMALIZATION
    private static String normalizeEmail(String value) {
        return value == null
                ? ""
                : value.trim().toLowerCase();
    }

    // EMAIL VALIDATION
    private static boolean validEmail(String email) {
        return EMAIL_PATTERN.matcher(email).matches();
    }
}
