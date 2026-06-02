package io.zkwebui.config;

import io.zkwebui.security.OidcRoleMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final OidcRoleMapper roleMapper;

    public SecurityConfig(OidcRoleMapper roleMapper) {
        this.roleMapper = roleMapper;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/login", "/error",
                        "/css/**", "/js/**", "/images/**", "/webjars/**", "/favicon.ico").permitAll()
                .requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
                // Legacy read-only rest lookup is intentionally unauthenticated (as in upstream zkui).
                .requestMatchers("/acd/**").permitAll()
                // Reads require an authenticated user; writes require ADMIN.
                .requestMatchers(HttpMethod.GET, "/api/**").hasAnyRole("ADMIN", "USER")
                .requestMatchers("/api/**").hasRole("ADMIN")
                .anyRequest().authenticated())
            .oauth2Login(oauth -> oauth
                .loginPage("/login")
                .userInfoEndpoint(userInfo -> userInfo.oidcUserService(roleMapper.userService()))
                .defaultSuccessUrl("/home", true))
            .logout(logout -> logout
                .logoutSuccessUrl("/login?logout")
                .invalidateHttpSession(true)
                .clearAuthentication(true))
            // JSON API and legacy rest are not browser-form driven; exclude them from CSRF.
            .csrf(csrf -> csrf.ignoringRequestMatchers("/api/**", "/acd/**"))
            // API callers get a plain 401; browsers are redirected to the login page.
            // The /api matcher is registered first so it wins for API paths, while everything
            // else falls through to the login-redirect entry point.
            .exceptionHandling(ex -> ex
                    .defaultAuthenticationEntryPointFor(
                            new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                            new AntPathRequestMatcher("/api/**"))
                    .defaultAuthenticationEntryPointFor(
                            new LoginUrlAuthenticationEntryPoint("/login"),
                            AnyRequestMatcher.INSTANCE));
        return http.build();
    }
}
