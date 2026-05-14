package com.nbc.ubd.caf.core.models;

import com.day.cq.tagging.Tag;
import com.day.cq.tagging.TagManager;
import com.day.cq.wcm.api.Page;
import com.nbc.ubd.caf.core.config.RunModesConfig;
import com.nbc.ubd.caf.core.services.CAFPermissionsService;
import com.nbc.ubd.caf.core.services.UserPreferencesService;
import com.nbc.ubd.caf.core.utilities.CAFUtils;
import org.apache.sling.api.SlingHttpServletRequest;
import org.apache.sling.api.SlingHttpServletResponse;
import org.apache.sling.api.resource.Resource;
import org.apache.sling.api.resource.ResourceResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.jcr.RepositoryException;
import javax.jcr.Session;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class FeaturedTagsModelTest {

    @Mock
    private SlingHttpServletRequest request;

    @Mock
    private SlingHttpServletResponse response;

    @Mock
    private Page currentPage;

    @Mock
    private ResourceResolver resourceResolver;

    @Mock
    private RunModesConfig runModesConfig;

    @Mock
    private UserPreferencesService userPreferencesService;

    @Mock
    private CAFPermissionsService cafPermissionsService;

    @Mock
    private TagManager tagManager;

    @Mock
    private Resource tagResource;

    @Mock
    private CAFUtils cafUtils;

    @Mock
    private Tag tag;

    @InjectMocks
    private FeaturedTagsModel featuredTagsModel;

    @BeforeEach
    public void setUp() throws RepositoryException {
        // Initialize mocks
        MockitoAnnotations.openMocks(this);

        //when(request.getRequestURI()).thenReturn("/content/test.html");
        //when(currentPage.getLanguage(false)).thenReturn(Locale.ENGLISH);
        when(resourceResolver.adaptTo(Session.class)).thenReturn(mock(Session.class));
    }


/*
    @Test
    public void testInit_WithUserPreferences_ShowComponent() throws RepositoryException {
        // Test when user preferences show component
        AzureUserPreferencesModel userPreferencesModel = mock(AzureUserPreferencesModel.class);
        when(userPreferencesModel.getUserPreferences()).thenReturn(Collections.emptyList());
        when(userPreferencesService.getUserPreferences(any(), any(), any(), any())).thenReturn(userPreferencesModel);
        when(userPreferencesService.GetUserPreferenceValue(any(), any())).thenReturn("on");

        featuredTagsModel.init();

        assertTrue(featuredTagsModel.isShowComponent(), "Component should be shown when preferences allow it.");
    }

    @Test
    public void testFeaturedTagsProcessing() throws RepositoryException {
        // Test if the featured tags are correctly processed and populated
        AzureUserPreferencesModel userPreferencesModel = mock(AzureUserPreferencesModel.class);
        when(userPreferencesModel.getUserPreferences()).thenReturn(Collections.singletonList(mock(AzureUserPreferenceModel.class)));
        when(userPreferencesService.getUserPreferences(any(), any(), any(), any())).thenReturn(userPreferencesModel);
        when(userPreferencesService.GetUserPreferenceValue(any(), any())).thenReturn("on");

        String preferredTags = "/content/cq:tags/tag1,/content/cq:tags/tag2";
        when(userPreferencesService.GetUserPreferenceValue(CAFConstants.USER_PREFERENCES.USER_SELECTED_FEATURED_IP.name(), userPreferencesModel.getUserPreferences())).thenReturn(preferredTags);

        featuredTagsModel.init();

        assertNotNull(featuredTagsModel.featuredTags, "Featured tags should not be null after processing.");
        assertEquals(2, featuredTagsModel.featuredTags.size(), "There should be two featured tags processed.");
    }

    @Test
    public void testGetTagIdFromTagPath() {
        // Test if tag ID is correctly retrieved from a tag path
        String tagPath = "/content/cq:tags/tag1";
        when(resourceResolver.getResource(anyString())).thenReturn(tagResource);
        when(tagResource.getValueMap()).thenReturn(mock(ValueMap.class));
        when(tagManager.resolve(tagPath)).thenReturn(tag);
        when(tag.getTagID()).thenReturn("tag1");

        String tagId = featuredTagsModel.getTagIdFromTagPath(tagPath);

        assertEquals("tag1", tagId, "The tag ID should be correctly resolved from the tag path.");
    }

    @Test
    public void testNoDefaultTagsMessage() throws RepositoryException {
        // Test if the default message is set correctly when no featured items are available
        when(userPreferencesService.getUserPreferences(any(), any(), any(), any())).thenReturn(null);
        when(userPreferencesService.GetUserPreferenceValue(any(), any())).thenReturn("off");

        featuredTagsModel.init();

        assertNotNull(featuredTagsModel.getNoDefaultText(), "The noDefaultText should be populated when there are no featured items.");
    }

    @Test
    public void testPermissionsCheck() throws RepositoryException {
        // Test the permissions check when there are IP or property tags
        when(runModesConfig.getRunModes()).thenReturn(Collections.singletonList("author"));
        when(cafPermissionsService.getIPFamiliesPropertiesndAssetTypesForUser(any(), any())).thenReturn(new TreeMap<>());
        when(userPreferencesService.GetUserPreferenceValue(any(), any())).thenReturn("on");

        featuredTagsModel.init();

        assertTrue(featuredTagsModel.isShowComponent(), "Component should be shown if user has the necessary permissions.");
    }

 */
}
