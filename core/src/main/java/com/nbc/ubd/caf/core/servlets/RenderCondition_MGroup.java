package com.nbc.ubd.caf.core.servlets;

import com.adobe.granite.ui.components.rendercondition.RenderCondition;
import com.adobe.granite.ui.components.rendercondition.SimpleRenderCondition;
import org.apache.commons.lang3.StringUtils;
import org.apache.jackrabbit.api.security.user.Authorizable;
import org.apache.jackrabbit.api.security.user.Group;
import org.apache.jackrabbit.api.security.user.UserManager;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.ResourceResolver;
import org.apache.sling.api.servlets.HttpConstants;
import org.apache.sling.api.servlets.SlingSafeMethodsServlet;
import org.apache.sling.servlets.annotations.SlingServletResourceTypes;
import org.osgi.framework.Constants;
import org.osgi.service.component.annotations.Component;

import javax.jcr.RepositoryException;
import javax.servlet.Servlet;
import java.io.IOException;
import java.util.Iterator;

@Component( service = Servlet.class, property = {
        Constants.SERVICE_DESCRIPTION + "=Custom CAF servlet to only show default group expiration settings on  m_* group (manual groups) pages" })
@SlingServletResourceTypes(resourceTypes = "caf/components/renderconditions/mgroupcheck", methods = HttpConstants.METHOD_GET)
public class RenderCondition_MGroup extends SlingSafeMethodsServlet {

    @Override
    protected void doGet(SlingHttpServletRequest request, SlingHttpServletResponse response) throws IOException {

        ResourceResolver resolver = request.getResourceResolver();

        String suffixPath = request.getRequestPathInfo().getSuffix();

        boolean show = false;

        if (StringUtils.isNotEmpty(suffixPath)) {
            try {
                UserManager userManager = resolver.adaptTo(UserManager.class);
                if (userManager != null) {
                    Authorizable auth = userManager.getAuthorizableByPath(suffixPath);
                    if (auth != null) {
                        if (auth.isGroup() && auth.getID().toLowerCase().startsWith("m_")) {
                            show = true;
                        }
                        else {
                            // is a user, check groups
                            Iterator<Group> groups = auth.memberOf();
                            while (groups.hasNext()) {
                                Group group = groups.next();
                                if (group.getID().toLowerCase().startsWith("m_")) {
                                    show = true;
                                    break;
                                }
                            }
                        }
                    }
                }
            } catch (RepositoryException e) {
                // Log if needed
            }
        }

        request.setAttribute(RenderCondition.class.getName(), new SimpleRenderCondition(show));
    }
}
