package com.nbc.ubd.caf.core.config;

import lombok.Getter;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.AttributeType;
import org.osgi.service.metatype.annotations.Designate;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;

@Getter
@Component(service = RSGJobSettingsConfig.class, immediate = true)
@Designate(ocd = RSGJobSettingsConfig.Cfg.class)
public class RSGJobSettingsConfig {

    @ObjectClassDefinition(name = "CAF RSG Job Config", description = "CAF RSG Job settings config")
    public @interface Cfg {

        String SFTP_HOSTNAME = "RSG SFTP Hostname";
        String SFTP_PORT = "RSG SFTP Port Number";
        String SFTP_U = "RSG SFTP UN";
        String SFTP_P = "RSG SFTP PW";
        String SFTP_FOLDER = "RSG SFTP FOLDER";
        String SFTP_ENABLED = "RSG SFTP Enabled true/false";
        String CHECK_TERM_DATES = "Check term dates in addition to FE status. Default is false.";
        String DO_REMOVALS = "Remove invalid / expired A_C company groups from A_P property groups";
        String DO_REPLICATION = "Enable/disable automatic replication";
        String DO_REPLICATE_ALL_GROUPS = "Enable/disable automatic replication of all groups";

        @AttributeDefinition(name = SFTP_HOSTNAME, description = SFTP_HOSTNAME, type = AttributeType.STRING)
        String rsgHostname() default "";

        @AttributeDefinition(name = SFTP_PORT, description = SFTP_PORT, type = AttributeType.INTEGER)
        int rsgPort() default 30022;

        @AttributeDefinition(name = SFTP_U, description = SFTP_U, type = AttributeType.STRING)
        String rsgU() default "";

        @AttributeDefinition(name = SFTP_P, description = SFTP_P, type = AttributeType.STRING)
        String rsgP() default "";

        @AttributeDefinition(name = SFTP_FOLDER, description = SFTP_FOLDER, type = AttributeType.STRING)
        String rsgFolder() default "";

        @AttributeDefinition(name = SFTP_ENABLED, description = SFTP_ENABLED, type = AttributeType.STRING)
        String rsgEnabled() default "";

        @AttributeDefinition(name = CHECK_TERM_DATES, description = CHECK_TERM_DATES, type = AttributeType.BOOLEAN)
        boolean doCheckTermDates() default false;

        @AttributeDefinition(name = DO_REMOVALS, description = DO_REMOVALS, type = AttributeType.BOOLEAN)
        boolean doRemovals() default true;

        @AttributeDefinition(name = DO_REPLICATION, description = DO_REPLICATION, type = AttributeType.BOOLEAN)
        boolean doReplication() default true;

        @AttributeDefinition(name = DO_REPLICATE_ALL_GROUPS, description = DO_REPLICATE_ALL_GROUPS, type = AttributeType.BOOLEAN)
        boolean doReplicateAllGroups() default true;
    }

    private String rsgHostname;
    private int rsgPort;
    private String rsgU;
    private String rsgP;
    private String rsgFolder;
    private String rsgEnabled;
    private boolean doCheckTermDates;
    private boolean doRemovals;
    private boolean doReplication;
    private boolean doReplicateAllGroups;

    @Activate
    protected void activate(final RSGJobSettingsConfig.Cfg cfg) {
        this.rsgHostname = cfg.rsgHostname();
        this.rsgPort = cfg.rsgPort();
        this.rsgU = cfg.rsgU();
        this.rsgP = cfg.rsgP();
        this.rsgFolder = cfg.rsgFolder();
        this.rsgEnabled = cfg.rsgEnabled();
        this.doCheckTermDates = cfg.doCheckTermDates();
        this.doRemovals = cfg.doRemovals();
        this.doReplication = cfg.doReplication();
        this.doReplicateAllGroups = cfg.doReplicateAllGroups();
    }

}