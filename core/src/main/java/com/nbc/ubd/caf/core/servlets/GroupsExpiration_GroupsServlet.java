package com.nbc.ubd.caf.core.servlets;

import com.nbc.ubd.caf.core.config.GroupMembershipExpirationsConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import org.apache.commons.lang3.StringUtils;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.resource.ValueMap;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingSafeMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.RepositoryException;
import javax.servlet.Servlet;
import java.io.IOException;
import java.util.Optional;

@Component(service = Servlet.class, property = {
        Constants.SERVICE_DESCRIPTION + "=Custom ASC servlet to retrieve default settings for group expirations"
})
@SlingServletResourceTypes(resourceTypes = "caf/components/services/groups-expiration", methods = HttpConstants.METHOD_GET)
public class GroupsExpiration_GroupsServlet extends SlingSafeMethodsServlet {

    private static final long serialVersionUID = 1L;

    @Reference
    private transient GroupMembershipExpirationsConfig groupMembershipExpirationsConfig;

    @Reference
    private transient RunModesConfig runModesConfig;

    private transient final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Override
    protected void doGet(SlingHttpServletRequest request, SlingHttpServletResponse response) throws IOException {

        if (!this.runModesConfig.getRunModes().contains(CAFConstants.AUTHOR)) {
            response.setStatus(SlingHttpServletResponse.SC_FORBIDDEN);
            return;
        }

        int defaultDaysOverall = groupMembershipExpirationsConfig.getExpiration_days();
        String overrideDaysStr = null;

        String groupId = Optional.ofNullable(request.getParameter("groupId"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .orElse(null);

        if (StringUtils.isNotEmpty(groupId)) {
            ResourceResolver resolver = request.getResourceResolver();

            UserManager userManager = resolver.adaptTo(UserManager.class);
            if (null != userManager) {
                try {
                    Authorizable authorizable = userManager.getAuthorizable(groupId);

                    if (authorizable != null) {
                        Resource groupResource = resolver.getResource(authorizable.getPath());
                        if (null != groupResource) {
                            ValueMap groupProps = groupResource.getValueMap();
                            Integer overrideDays = groupProps.get("./profile/" + CAFConstants.CAF_PROPERTY_OVERRIDE_EXPIRATION_DAYS, Integer.class);
                            if (overrideDays != null) {
                                overrideDaysStr = String.valueOf(overrideDays);
                            }
                        }
                    }
                } catch (RepositoryException e) {
                    throw new RuntimeException(e);
                }
            }
        }

        StringBuilder json = new StringBuilder("{\n");
        json.append("  \"defaultExpirationDays\": ").append(defaultDaysOverall);

        if (StringUtils.isNotEmpty(overrideDaysStr)) {
            json.append(",\n  \"overrideExpirationDays\": ").append(overrideDaysStr);
        }

        json.append("\n}");

        response.setContentType("application/json");
        response.getWriter().write(json.toString());
    }
}
