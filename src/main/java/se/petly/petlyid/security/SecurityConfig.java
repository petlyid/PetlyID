package se.petly.petlyid.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestHeaderRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import se.petly.petlyid.language.LanguageLoginHandler;

/**
 * Who can open which pages:
 *   Visitor (not logged in): home page, scanned tag pages, login, register, privacy, contact form
 *   Owner:  + "My pets", activating tags, editing their own pets and photos (checked in PetService),
 *           changing their own password (/my/password), deleting their own account (/my/delete,
 *           owners only, checked in AccountController), disconnecting their own tag
 *           (/pets/CODE/disconnect, only the tag's own owner, checked in DisconnectTagController)
 *   Admin:  + everything under /admin (including the feedback inbox), and editing every pet
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, LoginAttemptService loginAttempts,
                                   LanguageLoginHandler languageLoginHandler,
                                   SessionRegistry sessionRegistry) throws Exception {
        http
            // Max 5 login attempts per email and 20 in total per visitor address per 15 minutes (LoginAttemptService)
            .addFilterBefore(new LoginRateLimitFilter(loginAttempts), UsernamePasswordAuthenticationFilter.class)
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/", "/t/**", "/login", "/register", "/privacy", "/contact",
                                 "/css/**", "/images/**", "/js/**", "/robots.txt", "/error").permitAll()
                .requestMatchers("/admin/**").hasRole("ADMIN")
                .requestMatchers("/my/**", "/pets/*/edit", "/pets/*/steps/*", "/pets/*/photo", "/pets/*/photo/remove",
                                 "/pets/*/lost", "/pets/*/found", "/pets/*/disconnect").hasAnyRole("OWNER", "ADMIN")
                // Anything not listed above is blocked, so a new URL is closed until it gets a rule
                .anyRequest().denyAll())
            .formLogin(form -> form
                .loginPage("/login")
                // switch to the user's saved language, then go back to the page they wanted
                // (e.g. "activate this tag"), else My pets
                .successHandler(languageLoginHandler)
                .permitAll())
            // Only remember real pages to go back to after logging in (see pagesToReturnTo)
            .requestCache(cache -> cache.requestCache(returnAfterLogin()))
            // An upload from an edit page whose login or token ran out goes back to that page
            .exceptionHandling(ex -> ex.accessDeniedHandler(new ExpiredPageHandler()))
            // One signed-in session per account. Logging in somewhere new signs out the old
            // session (on its next click it goes to the login page with a note), so a phone left
            // logged in at a friend's place is signed out as soon as you log in again yourself.
            .sessionManagement(session -> session
                .maximumSessions(1)
                .sessionRegistry(sessionRegistry)
                .expiredUrl("/login?signedOut"))
            .logout(logout -> logout
                .logoutSuccessUrl("/?logout")
                .permitAll());
        // CSRF protection is on by default; Thymeleaf adds the token to every th:action form.
        return http.build();
    }

    /**
     * The page someone is sent back to after logging in. Only pages that need a login are kept:
     * a browser fetching something extra in the background while the login page is open (Safari
     * asks for /apple-touch-icon.png, for example) would otherwise replace "activate this tag",
     * and after logging in the owner would land on that address and see "Not allowed".
     */
    static HttpSessionRequestCache returnAfterLogin() {
        HttpSessionRequestCache cache = new HttpSessionRequestCache();
        cache.setRequestMatcher(pagesToReturnTo());
        return cache;
    }

    static RequestMatcher pagesToReturnTo() {
        PathPatternRequestMatcher.Builder get = PathPatternRequestMatcher.withDefaults();
        return new AndRequestMatcher(
                new OrRequestMatcher(
                        get.matcher(HttpMethod.GET, "/my/**"),
                        get.matcher(HttpMethod.GET, "/pets/**"),
                        get.matcher(HttpMethod.GET, "/admin/**")),
                // not a script's background request
                new NegatedRequestMatcher(new RequestHeaderRequestMatcher("X-Requested-With", "XMLHttpRequest")));
    }

    /** Keeps track of who is logged in where (see UserSessions). */
    @Bean
    SessionRegistry sessionRegistry() {
        return new SessionRegistryImpl();
    }

    /** Tells the registry when a session ends (logout or timeout), so it doesn't fill up. */
    @Bean
    static HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    /** Stores passwords as bcrypt hashes. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }
}
