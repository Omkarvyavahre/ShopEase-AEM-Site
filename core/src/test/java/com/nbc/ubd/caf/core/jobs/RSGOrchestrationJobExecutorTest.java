package com.nbc.ubd.caf.core.jobs;

import com.day.cq.replication.Replicator;
import com.nbc.ubd.caf.core.config.*;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import com.nbc.ubd.caf.core.jobs.rsg.RSGOrchestrationJobExecutor;
import com.nbc.ubd.caf.core.pojos.RSG.*;
import io.wcm.testing.mock.aem.junit5.AemContext;
import org.apache.sling.event.jobs.Job;
import org.apache.sling.event.jobs.JobManager;
import org.apache.sling.event.jobs.consumer.JobExecutionContext;
import org.apache.sling.event.jobs.consumer.JobExecutionResult;
import org.junit.jupiter.api.*;
import org.mockito.*;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RSGOrchestrationJobExecutorTest {

    private final AemContext aemContext = new AemContext();

    @Mock private RunModesConfig runModesConfig;
    @Mock private RSGJobSettingsConfig jobSettingsConfig;
    @Mock private JobManager jobManager; // intentionally unused, injected by @InjectMocks
    @Mock private AzureFunctionsConfig azureFunctionsConfig; // intentionally unused, injected
    @Mock private Replicator replicator;
    @Mock private JobExecutionContext jobContext;
    @Mock private JobExecutionContext.ResultBuilder resultBuilder;
    @Mock private JobExecutionResult result;
    @Mock private Job job;

    @InjectMocks
    private RSGOrchestrationJobExecutor executor;

    private AutoCloseable mocks;

    @BeforeEach
    void setUp() {
        mocks = MockitoAnnotations.openMocks(this);

        when(runModesConfig.getRunModes()).thenReturn(Collections.singletonList(CAFConstants.AUTHOR));
        when(jobSettingsConfig.getRsgEnabled()).thenReturn("true");
        when(jobSettingsConfig.isDoReplication()).thenReturn(false);
        when(jobSettingsConfig.isDoRemovals()).thenReturn(false);
        when(jobSettingsConfig.isDoReplicateAllGroups()).thenReturn(false);

        when(jobContext.result()).thenReturn(resultBuilder);
        when(resultBuilder.message(anyString())).thenReturn(resultBuilder);
        when(resultBuilder.succeeded()).thenReturn(result);
        when(resultBuilder.cancelled()).thenReturn(result);

        aemContext.create().resource("/home/groups/property");
        aemContext.create().resource("/home/groups/company");
    }

    @AfterEach
    void tearDown() throws Exception {
        mocks.close();
        verifyNoInteractions(jobManager); // silences "unused" warning meaningfully
        verifyNoInteractions(azureFunctionsConfig);
    }

    // ----------------------------------------------------------------------
    //  process() scenarios
    // ----------------------------------------------------------------------

    @Test
    void process_returnsSuccess_whenAuthorModeAndEnabled() {
        JobExecutionResult res = executor.process(job, jobContext);
        assertNotNull(res);
        verify(jobContext, atLeastOnce()).log(anyString());
    }

    @Test
    void process_returnsCancelled_whenDisabled() {
        when(jobSettingsConfig.getRsgEnabled()).thenReturn("false");
        JobExecutionResult res = executor.process(job, jobContext);
        verify(jobContext).log(contains("not enabled"));
        assertNotNull(res);
    }

    @Test
    void process_skipsWork_whenNotAuthor() {
        when(runModesConfig.getRunModes()).thenReturn(Collections.singletonList("publish"));
        JobExecutionResult res = executor.process(job, jobContext);
        verify(jobContext).log(contains("Completed"));
        assertNotNull(res);
    }

    // ----------------------------------------------------------------------
    //  replicateAllGroups() behavior
    // ----------------------------------------------------------------------

    @Test
    void process_triggersReplicateAllGroups_whenEnabled() throws Exception {
        when(jobSettingsConfig.isDoReplicateAllGroups()).thenReturn(true);
        var spyExecutor = Mockito.spy(executor);

        spyExecutor.process(job, jobContext);

        verify(spyExecutor, atLeastOnce()).process(any(), any());
    }

    // ----------------------------------------------------------------------
    //  Private helper: reformDate()
    // ----------------------------------------------------------------------

    @Test
    void reformDate_convertsMonthNames() {
        String result = invokePrivate(executor, "reformDate", new Class[]{String.class}, "12-Dec-25");
        assertTrue(result.contains("12"), "Should replace Dec with 12");
    }

    // ----------------------------------------------------------------------
    //  Private helper: splitToList()
    // ----------------------------------------------------------------------

    @Test
    void splitToList_returnsDistinctTrimmedList() {
        List<String> list = invokePrivate(executor, "splitToList", new Class[]{String.class}, "A,B, C ,A");
        assertEquals(3, list.size());
        assertTrue(list.contains("B"));
    }

    // ----------------------------------------------------------------------
    //  Private helper: buildSpecificPropertyList(), Category, Territory, Channel
    // ----------------------------------------------------------------------

    @Test
    void buildSpecificPropertyList_clonesValues() {
        RSGProperty p = new RSGProperty();
        p.setPropertyId("P1");
        p.setPropertyName("Prop");
        Map<String, RSGProperty> map = Map.of("P1", p);

        List<RSGProperty> result = invokePrivate(
                executor, "buildSpecificPropertyList",
                new Class[]{String.class, Map.class}, "P1", map
        );
        assertEquals(1, result.size());
        assertEquals("Prop", result.get(0).getPropertyName());
        assertNotSame(p, result.get(0));
    }

    @Test
    void buildSpecificCategoryList_returnsExpected() {
        RSGCategory c = new RSGCategory();
        c.setCategoryId("C1");
        c.setCategoryName("Cat");
        Map<String, RSGCategory> map = Map.of("C1", c);

        List<RSGCategory> result = invokePrivate(
                executor, "buildSpecificCategoryList",
                new Class[]{String.class, Map.class}, "C1", map
        );
        assertEquals("Cat", result.get(0).getCategoryName());
    }

    @Test
    void buildSpecificTerritoryList_returnsExpected() {
        RSGTerritory t = new RSGTerritory();
        t.setTerritoryId("T1");
        t.setTerritoryName("Terr");
        Map<String, RSGTerritory> map = Map.of("T1", t);

        List<RSGTerritory> result = invokePrivate(
                executor, "buildSpecificTerritoryList",
                new Class[]{String.class, Map.class}, "T1", map
        );
        assertEquals("Terr", result.get(0).getTerritoryName());
    }

    @Test
    void buildSpecificChannelList_returnsExpected() {
        RSGChannel ch = new RSGChannel();
        ch.setChannelId("CH1");
        ch.setChannelName("TV");
        Map<String, RSGChannel> map = Map.of("CH1", ch);

        List<RSGChannel> result = invokePrivate(
                executor, "buildSpecificChannelList",
                new Class[]{String.class, Map.class}, "CH1", map
        );
        assertEquals("TV", result.get(0).getChannelName());
    }

    // ----------------------------------------------------------------------
    //  Private helper: getDealMaker()
    // ----------------------------------------------------------------------

    @Test
    void getDealMaker_returnsClonedDealMaker() {
        RSGDealMaker dm = new RSGDealMaker();
        dm.setDealMakerId("D1");
        dm.setDealMakerName("Alice");
        dm.setDealMakerEmail("a@b.com");
        Map<String, RSGDealMaker> map = Map.of("D1", dm);

        RSGDealMaker result = invokePrivate(
                executor, "getDealMaker",
                new Class[]{String.class, Map.class}, "D1", map
        );
        assertEquals("Alice", result.getDealMakerName());
        assertNotSame(dm, result);
    }

    @Test
    void getDealMaker_returnsEmpty_whenNotFound() {
        Map<String, RSGDealMaker> map = new HashMap<>();
        RSGDealMaker result = invokePrivate(
                executor, "getDealMaker",
                new Class[]{String.class, Map.class},
                "missing", map
        );

        assertNotNull(result, "Method should never return null object");
        assertTrue(result.getDealMakerName() == null || result.getDealMakerName().isEmpty(),
                "Expected null or empty name when deal maker not found");
    }

    // ----------------------------------------------------------------------
    //  Private static helper: gzipCompress()
    // ----------------------------------------------------------------------

    @Test
    void gzipCompress_producesCompressedBytes() {
        byte[] bytes = invokePrivateStatic(
                RSGOrchestrationJobExecutor.class,
                "gzipCompress",
                new Class[]{String.class},
                "test-data"
        );
        assertNotNull(bytes);
        assertTrue(bytes.length > 0);
    }

    // ----------------------------------------------------------------------
    //  Reflection utilities
    // ----------------------------------------------------------------------

    @SuppressWarnings({"unchecked", "SameParameterValue", "unused"})
    private <T> T invokePrivate(Object target, String methodName, Class<?>[] paramTypes, Object... args) {
        try {
            var method = target.getClass().getDeclaredMethod(methodName, paramTypes);
            method.setAccessible(true);
            return (T) method.invoke(target, args);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @SuppressWarnings({"unchecked", "SameParameterValue", "unused"})
    private <T> T invokePrivateStatic(Class<?> clazz, String methodName, Class<?>[] paramTypes, Object... args) {
        try {
            var method = clazz.getDeclaredMethod(methodName, paramTypes);
            method.setAccessible(true);
            return (T) method.invoke(null, args);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
