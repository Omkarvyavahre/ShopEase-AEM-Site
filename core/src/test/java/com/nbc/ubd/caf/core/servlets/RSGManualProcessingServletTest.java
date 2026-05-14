package com.nbc.ubd.caf.core.servlets;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.nbc.ubd.caf.core.constants.CAFConstants;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.event.jobs.JobManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.*;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class RSGManualProcessingServletTest {

    @Mock
    private JobManager jobManager;

    @Mock
    private SlingHttpServletRequest request;

    @Mock
    private SlingHttpServletResponse response;

    @InjectMocks
    private RSGManualProcessingServlet servlet;

    private StringWriter responseWriter;

    /** Keep reference to AutoCloseable for proper cleanup */
    private AutoCloseable mocks;

    @BeforeEach
    void setUp() throws Exception {
        mocks = MockitoAnnotations.openMocks(this);
        responseWriter = new StringWriter();
        when(response.getWriter()).thenReturn(new PrintWriter(responseWriter));
    }

    @AfterEach
    void tearDown() throws Exception {
        if (mocks != null) {
            mocks.close();
        }
    }

    @Test
    void testDoGet_WithAllParameters_ShouldInvokeJobManagerAndReturnJson() throws Exception {
        // Arrange
        when(request.getParameter(CAFConstants.QSTRING_CONTRACT_NUMBERS)).thenReturn("123,456");
        when(request.getParameter(CAFConstants.QSTRING_DO_JOBS)).thenReturn("true");
        when(request.getParameter(CAFConstants.QSTRING_RSG_DO_POSITIVE_JOB)).thenReturn("1");
        when(request.getParameter(CAFConstants.QSTRING_RSG_DO_NEGATIVE_JOB)).thenReturn("0");
        when(request.getParameter(CAFConstants.QSTRING_RSG_DO_INACTIVATE_JOB)).thenReturn("false");
        when(request.getParameter(CAFConstants.QSTRING_RSG_DO_COMPANY_CUG_ADDS)).thenReturn("yes");
        when(request.getParameter(CAFConstants.QSTRING_RSG_DO_REPLICATE_GROUPS)).thenReturn("no");

        // Act
        servlet.doGet(request, response);

        // Assert
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> mapCaptor =
                ArgumentCaptor.forClass((Class<Map<String, Object>>) (Class<?>) Map.class);
        verify(jobManager).addJob(eq(CAFConstants.RSG_SFTP_ORCHESTRATION_TOPIC), mapCaptor.capture());

        Map<String, Object> message = mapCaptor.getValue();
        assertEquals("123,456", message.get(CAFConstants.QSTRING_CONTRACT_NUMBERS));
        assertEquals("true", message.get(CAFConstants.QSTRING_DO_JOBS));
        assertEquals("1", message.get(CAFConstants.QSTRING_RSG_DO_POSITIVE_JOB));

        // Verify JSON response
        JsonObject json = JsonParser.parseString(responseWriter.toString().trim()).getAsJsonObject();
        assertEquals("success", json.get("status").getAsString());
        assertEquals(CAFConstants.RSG_SFTP_ORCHESTRATION_TOPIC, json.get("topic").getAsString());

        JsonArray params = json.getAsJsonArray("parameters");
        assertNotNull(params);
        assertEquals(7, params.size());
    }

    @Test
    void testDoGet_WithNoParameters_ShouldStillReturnValidJson() throws Exception {
        when(request.getParameter(anyString())).thenReturn(null);

        servlet.doGet(request, response);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> mapCaptor =
                ArgumentCaptor.forClass((Class<Map<String, Object>>) (Class<?>) Map.class);
        verify(jobManager).addJob(eq(CAFConstants.RSG_SFTP_ORCHESTRATION_TOPIC), mapCaptor.capture());

        Map<String, Object> message = mapCaptor.getValue();
        assertTrue(message.isEmpty(), "Message map should be empty");

        JsonObject json = JsonParser.parseString(responseWriter.toString().trim()).getAsJsonObject();
        assertEquals("success", json.get("status").getAsString());
        assertEquals(CAFConstants.RSG_SFTP_ORCHESTRATION_TOPIC, json.get("topic").getAsString());
        assertEquals(0, json.getAsJsonArray("parameters").size());
    }
}
