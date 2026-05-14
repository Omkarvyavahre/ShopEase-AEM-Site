package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = AuthorConnectionConfig.class, immediate = true)
@Designate(ocd = AuthorConnectionConfig.Cfg.class)
public class AuthorConnectionConfig {

    @ObjectClassDefinition(name = "CAF Author Instance Settings", description = "CAF Author Instance Settings")
    public @interface Cfg {

        String AUTHOR_U_NAME = "Username";
        String AUTHOR_U_DESCRIPTION = "Username to call servlets on author";
        String AUTHOR_P_NAME = "Password";
        String AUTHOR_P_DESCRIPTION = "Password to call servlets on author";

        @AttributeDefinition(name = AUTHOR_U_NAME, description = AUTHOR_U_DESCRIPTION, type = AttributeType.STRING)
        String author_servlet_u() default "";

        @AttributeDefinition(name = AUTHOR_P_NAME, description = AUTHOR_P_DESCRIPTION, type = AttributeType.STRING)
        String author_servlet_p() default "";
    }

    private String author_servlet_u;
    private String author_servlet_p;

    @Activate
    protected void activate(final AuthorConnectionConfig.Cfg cfg) {
        this.author_servlet_u = cfg.author_servlet_u();
        this.author_servlet_p = cfg.author_servlet_p();
    }

}