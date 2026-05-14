package com.nbc.ubd.caf.core.services;

import com.nbc.ubd.caf.core.constants.CAFConstants;
import org.apache.commons.lang3.StringUtils;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.resource.LoginException;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ResourceResolverFactory;
import org.apache.sling.auth.core.spi.AuthenticationInfo;
import org.apache.sling.auth.core.spi.AuthenticationInfoPostProcessor;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.RepositoryException;
import javax.jcr.Session;
import javax.jcr.Value;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;

@Component(name = "UserLoggedInService", service = AuthenticationInfoPostProcessor.class, immediate = true)

public class UserLoggedInService implements AuthenticationInfoPostProcessor {

    /**
     * This class generate Last activity property of any user profile
     *
     * @param authenticationinfo
     * @param servletrequest
     * @param servletresponse
     */

    @Reference
    private transient ResourceResolverFactory resolverFactory;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    final String login = "login";
    final String activity = "activity";

    /**
     * Users last login and activity datetime will be captured
     */
    @Override
    public void postProcess(AuthenticationInfo info, HttpServletRequest request, HttpServletResponse response) {

        if (null != request
                && null != request.getSession()
                && null != request.getSession().getId()) {

            String j_validate = request.getParameter("j_validate");
            if (null != j_validate && j_validate.equalsIgnoreCase("true")) {

                // this block is encountered at first successful login of the user's session
                logLastActivity(info, login);
            }
        }

        if (null == info || StringUtils.isEmpty(info.getAuthType()) // these occur whenever a user is not logged in and is attempting to access any resource
                || (null != request && !StringUtils.isEmpty(request.getServletPath()) && !request.getServletPath().startsWith("/content/asset-share-commons")
                && !request.getServletPath().startsWith(CAFConstants.CAF_DAM_ROOT)) // only log activity from an ASC page or CAF DAM asset
        ) {
            return;
        } else {
            logLastActivity(info, activity);
        }

    }

    private void logLastActivity(AuthenticationInfo info, String type) {

        try (ResourceResolver infoResourceResolver = resolverFactory.getResourceResolver(info)) {

            Session session = infoResourceResolver.adaptTo(Session.class);
            UserManager userManager = infoResourceResolver.adaptTo(UserManager.class);

            if (null != session && null != userManager) {
                Authorizable auth = userManager.getAuthorizable(session.getUserID());

                //Anonymous users need not be checked
                if (null != auth) {
                    //Profile will have a new property
                    boolean doWrite = true;

                    if (!type.equals(login)) {
                        if (auth.hasProperty(CAFConstants.PROFILE_LAST_ACTIVITY_TIME)) {
                            Value[] values = auth.getProperty(CAFConstants.PROFILE_LAST_ACTIVITY_TIME);
                            if (null != values) {
                                Calendar lastWrite = values[0].getDate();
                                if (null != lastWrite) {
                                    int x = 5;
                                    Calendar timeAtXMinutesAgo = Calendar.getInstance();
                                    timeAtXMinutesAgo.add(Calendar.MINUTE, -x);
                                    if (lastWrite.after(timeAtXMinutesAgo)) {
                                        doWrite = false;
                                    }
                                }
                            }
                        }
                    }

                    if (doWrite) {
                        logger.info(CAFConstants.AUDIT + auth.getID() + " " + CAFConstants.COLON + " activity logged for {}", auth.getID());

                        SimpleDateFormat sdf = new SimpleDateFormat(CAFConstants.CALENDAR_SIMPLE_DATE_FORMAT);
                        Value dt = session.getValueFactory().createValue(sdf.format(new Date()));
                        Value dateAsText = session.getValueFactory().createValue(CAFConstants.DATE);
                        if (type.equals(login)) {
                            auth.setProperty(CAFConstants.PROFILE_LAST_LOGGED_ON, dt);
                            auth.setProperty(CAFConstants.PROFILE_LAST_LOGGED_ON + CAFConstants.PROPERTY_TYPEHINT_SUFFIX, dateAsText);
                            logger.info(CAFConstants.AUDIT + auth.getID() + " " + CAFConstants.COLON + " login detected for {}", auth.getID());
                        }

                        auth.setProperty(CAFConstants.PROFILE_LAST_ACTIVITY_TIME, dt);
                        auth.setProperty(CAFConstants.PROFILE_LAST_ACTIVITY_TIME + CAFConstants.PROPERTY_TYPEHINT_SUFFIX, dateAsText);

                        session.refresh(true);
                        session.save();
                    }
                }
            }
        } catch (RepositoryException | IllegalArgumentException e) {
            logger.error("error", e);
        }
        catch (LoginException e) {
            logger.error("login exception. error message: {}", e.getMessage());
        }
    }
}