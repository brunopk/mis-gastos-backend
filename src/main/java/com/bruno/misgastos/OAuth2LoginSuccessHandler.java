package com.bruno.misgastos;

import com.bruno.misgastos.services.google.GoogleAuthService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

// TODO: CONTINUE Modify to redirect to http://localhost:5173 (configurable through properties) it
// may be the frontend or another URL

/**
 * Used to determine if user are correctly authenticated or not. <code>OAuth2LoginSuccessHandler</code> are passed to
 * the <code>oauth2Login</code> method :
 * <br>
 * <br>
 * <code>
 * ...
 * .oauth2Login(oauth2LoginCustomizer -> oauth2LoginCustomizer.successHandler(oAuth2LoginSuccessHandler))
 * ...
 * </code>
 * <br>
 * <br>
 * In production-grade systems, applications commonly persist this data in a database so background jobs and scheduled
 * tasks can later invoke Google APIs on behalf of the user without requiring an active session.
 */
@Component
public class OAuth2LoginSuccessHandler extends SavedRequestAwareAuthenticationSuccessHandler {

  private final GoogleAuthService googleAuthService;

  @Autowired
  public OAuth2LoginSuccessHandler(GoogleAuthService googleAuthService, Environment env) {
    this.googleAuthService = googleAuthService;
    setDefaultTargetUrl(env.getRequiredProperty("mis-gastos.success-auth-url"));
  }

  @Override
  public void onAuthenticationSuccess(
      HttpServletRequest request, HttpServletResponse response, Authentication authentication)
      throws IOException, ServletException {
    googleAuthService.processOAuthLogin(authentication);
    super.onAuthenticationSuccess(request, response, authentication);
  }
}
