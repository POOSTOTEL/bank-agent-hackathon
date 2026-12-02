package by.bankagent.facade.session;

import java.time.Clock;
import java.util.List;

import by.bankagent.facade.FacadeProperties;
import by.bankagent.facade.session.SessionInterceptor.UntrustedContextRemover;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Puts the external API behind the session token; only the demo sign-in itself is open. */
@Configuration(proxyBeanMethods = false)
class SessionWebConfiguration implements WebMvcConfigurer {

    private static final String API = "/api/**";
    private static final List<String> OPEN_PATHS = List.of("/api/v1/demo/clients", "/api/v1/sessions");

    private final SessionTokenCodec tokens;
    private final ClientOccupancy occupancy;

    SessionWebConfiguration(SessionTokenCodec tokens, ClientOccupancy occupancy) {
        this.tokens = tokens;
        this.occupancy = occupancy;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new UntrustedContextRemover()).addPathPatterns(API);
        registry.addInterceptor(new SessionInterceptor(tokens, occupancy)).addPathPatterns(API).excludePathPatterns(OPEN_PATHS);
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new SessionPrincipalResolver());
    }

    @Configuration(proxyBeanMethods = false)
    static class TokenConfiguration {

        @Bean
        SessionTokenCodec sessionTokenCodec(FacadeProperties properties, Clock clock) {
            return new SessionTokenCodec(properties.sessionTokenSecret(), clock);
        }
    }

    /** Gives a controller method the principal the interceptor has authenticated. */
    private static final class SessionPrincipalResolver implements HandlerMethodArgumentResolver {

        @Override
        public boolean supportsParameter(MethodParameter parameter) {
            return parameter.getParameterType().equals(SessionPrincipal.class);
        }

        @Override
        public Object resolveArgument(
                MethodParameter parameter, @Nullable ModelAndViewContainer container, NativeWebRequest request,
                @Nullable WebDataBinderFactory binderFactory) {
            Object principal = request.getAttribute(SessionInterceptor.PRINCIPAL_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
            if (principal == null) {
                throw new IllegalStateException("A handler of an open path asks for the session principal");
            }
            return principal;
        }
    }
}
