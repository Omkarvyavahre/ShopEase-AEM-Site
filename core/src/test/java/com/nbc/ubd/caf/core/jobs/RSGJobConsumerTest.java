package com.nbc.ubd.caf.core.jobs;

import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.SftpException;
import com.nbc.ubd.caf.core.config.RSGJobSettingsConfig;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.jobs.rsg.RSGOrchestrationJobExecutor;
import io.wcm.testing.mock.aem.junit5.AemContext;
import io.wcm.testing.mock.aem.junit5.AemContextExtension;
import org.apache.sling.api.resource.LoginException;
import org.apache.sling.api.resource.ResourceResolverFactory;
import org.apache.sling.event.jobs.Job;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;

@ExtendWith({AemContextExtension.class, MockitoExtension.class})
class RSGJobConsumerTest {
    AemContext context = new AemContext();

    @Mock
    private ResourceResolverFactory resolverFactory;

    @Mock
    private Job job;

    @Mock
    private transient RunModesConfig runModesConfig;

    @Spy
    private RSGOrchestrationJobExecutor mockedJobExecutor;

    @Mock
    private JSch jsch;

    @Mock
    private ChannelSftp channelSftp;

    @Mock
    private RSGJobSettingsConfig rsgConfig;

    @Mock
    com.jcraft.jsch.Session jschSession;

    @InjectMocks
    @Spy
    private RSGOrchestrationJobExecutor injectedJobExecutor = new RSGOrchestrationJobExecutor();

    private List<String> mockRunModes = new ArrayList<>();

    final String testFilesPath = "src/test/resources/jobs/";
    private final String agentCompaniesFilename = "StnAgent.csv";
    private final String licenseeCompaniesFilename = "StnLicensee.csv";
    private final String productGroupRightsFilename = "ProductGroupRights.csv";
    private final String dldicoFilename = "Dldico.csv";

    @BeforeEach
    void setUp() throws LoginException, SftpException, JSchException, IOException {

        String rsgSftpFolder = "fakse-sftp-folder";

        context.registerService(RSGJobSettingsConfig.class, rsgConfig);
        mockRunModes.add(CAFConstants.AUTHOR);
        lenient().when(runModesConfig.getRunModes()).thenReturn(mockRunModes);
        lenient().when(resolverFactory.getServiceResourceResolver(any())).thenReturn(context.resourceResolver());
        lenient().when(rsgConfig.getRsgU()).thenReturn("fake-sftp-username");
        lenient().when(rsgConfig.getRsgHostname()).thenReturn("fake-sftp-host");
        lenient().when(rsgConfig.getRsgPort()).thenReturn(22);
        lenient().when(rsgConfig.getRsgP()).thenReturn("fake-sftp-password");
        lenient().when(rsgConfig.getRsgFolder()).thenReturn(rsgSftpFolder);

        lenient().doReturn(channelSftp).when(injectedJobExecutor).getChannelSFTP();

        // agent company test file
        File agentCompanyTestFile = new File(testFilesPath + agentCompaniesFilename);
        InputStream istreamAgentCompaniesTest = Files.newInputStream(agentCompanyTestFile.toPath());
        lenient().when(channelSftp.get(rsgSftpFolder + "/" + agentCompaniesFilename)).thenReturn(istreamAgentCompaniesTest);

        // licensee company test file
        File licenseeCompanyTestFile = new File(testFilesPath + licenseeCompaniesFilename);
        InputStream istreamLicenseeCompaniesTest = Files.newInputStream(licenseeCompanyTestFile.toPath());
        lenient().when(channelSftp.get(rsgSftpFolder + "/" + licenseeCompaniesFilename)).thenReturn(istreamLicenseeCompaniesTest);

        // product group rights test file
        File productGroupRightsFile = new File(testFilesPath + productGroupRightsFilename);
        InputStream istreamProductGroupRightsTest = Files.newInputStream(productGroupRightsFile.toPath());
        lenient().when(channelSftp.get(rsgSftpFolder + "/" + productGroupRightsFilename)).thenReturn(istreamProductGroupRightsTest);

        // product group rights test file
        File dldicoFile = new File(testFilesPath + dldicoFilename);
        InputStream istreamDldicoTest = Files.newInputStream(dldicoFile.toPath());
        lenient().when(channelSftp.get(rsgSftpFolder + "/" + dldicoFilename)).thenReturn(istreamDldicoTest);
    }

}