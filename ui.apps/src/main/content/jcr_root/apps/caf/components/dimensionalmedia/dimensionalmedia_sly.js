
"use strict";

use( function(){
    var EDITOR_CONST = {
            DD_TARGET: com.day.cq.wcm.api.components.DropTarget.CSS_CLASS_PREFIX + "image ",
            TOUCHUI_PLACEHOLDER: "cq-placeholder ",
            CLASSIC_PLACEHOLDER: "cq-image-placeholder"
        },
        METADATA_NODE = com.day.cq.dam.api.s7dam.constants.S7damConstants.S7_ASSET_METADATA_NODE,
        S7_TYPE_NODE = com.day.cq.dam.api.s7dam.constants.S7damConstants.PN_S7_TYPE,
        SCENE7_FILE_PROP = METADATA_NODE + "/metadata/dam:scene7File",
        SCENE7_FILE_THREED = "ThreeD",
        VIEWER_PRESET_JCR = "/libs/dam/viewers/default/jcr:content",
        PROP_KEY = {
            sdkRoot : "sdkRootPath",
            sdkVersion: "sdkVersion",
            viewerRoot: "viewerRootPath",
            viewerVersion: "viewerVersion",
            lastReplication: "cq:lastReplicationAction"
        },
        //OOTB Default viewer preset
        OOTB_DEFAULT_VP = "/etc/dam/presets/viewer/Dimensional|DIMENSIONAL|false",
        //String representing empty viewer preset
        EMPTY_VP = "||";

    //locale
    var pageLocale = inheritedPageProperties["jcr:language"];
    if (!pageLocale) {
        pageLocale = "en"; //default to English when page doesn't have language setup.
    }

    var isDMEnabled = false;
    var isDMS7Enabled = false;

    var featureManager = sling.getService(org.apache.sling.featureflags.Features);

    //Is S7 enabled?
    if (featureManager.getFeature(com.day.cq.dam.entitlement.api.EntitlementConstants.ASSETS_SCENE7_FEATURE_FLAG_PID)!=null &&
        featureManager.isEnabled(com.day.cq.dam.entitlement.api.EntitlementConstants.ASSETS_SCENE7_FEATURE_FLAG_PID)) {
        isDMS7Enabled = true;
    }

    //Is DM enabled?
    if (featureManager.getFeature(com.day.cq.dam.entitlement.api.EntitlementConstants.ASSETS_DYNAMICMEDIA_FEATURE_FLAG_PID)!=null &&
        featureManager.isEnabled(com.day.cq.dam.entitlement.api.EntitlementConstants.ASSETS_DYNAMICMEDIA_FEATURE_FLAG_PID)) {
        isDMEnabled = true;
    }

    //Is WCM mode disabled? - for publish side
    var isWCMDisabled = (com.day.cq.wcm.api.WCMMode.fromRequest(request) == com.day.cq.wcm.api.WCMMode.DISABLED);

    //CAF set these two manually. Mimic author mode always, and always assume DM7 is on so that the viewer will continue.
    isWCMDisabled = false;
    isDMS7Enabled = true;

    //Is the editor in touchUI mode?
    var isTouchUI = com.day.cq.wcm.foundation.Placeholder.isAuthoringUIModeTouch(request);
    var placeholderCSS = EDITOR_CONST.DD_TARGET;
    if (isTouchUI) {
        placeholderCSS = EDITOR_CONST.TOUCHUI_PLACEHOLDER + placeholderCSS;
    }
    else if (!isWCMDisabled) {
        placeholderCSS += EDITOR_CONST.CLASSIC_PLACEHOLDER
    }

    //Current component ID
    var componentId = "dimensionalmedia_" + getHashCode(resource.getPath());

    var viewerNode = null,
        s7sdkPath = "",
        viewerPath = "",
        s7viewerPath = "";
    if (currentSession.nodeExists(VIEWER_PRESET_JCR)) {
        viewerNode = currentSession.getNode(VIEWER_PRESET_JCR);
        var viewerRootPath = viewerNode.getProperty(PROP_KEY.viewerRoot).getString();
        var viewerVersion = viewerNode.getProperty(PROP_KEY.viewerVersion).getString();
        s7viewerPath = request.contextPath + viewerRootPath + viewerVersion + "/";
    }

    // CAF customization to allow asset path to be added via URL
    var fileReference = null;
    var pathname = request.pathInfo;
    var startIndex = pathname.indexOf('/content/dam');
    if (startIndex !== -1) {
        fileReference = pathname.slice(startIndex);
    }

    //Asset Info
    // CAF comment next line and add var to following line
    // //var fileReference = properties['./fileReference'],
    var assetNode = null,
        assetPath = "",
        assetType = "",
        modelUrl = "",
        assetID = fileReference,  // default to asset path for non-remote asset
        s7assetType = "",
        viewerPreset = properties['s7ViewerPreset'],
        viewerPresetPath = viewerPreset;

    //Default parameters from design dialog
    var defaultVP = currentStyle['./defVPDimensional'];

    // CAF comment entire block
    /*
    if (fileReference && currentSession.nodeExists(fileReference) ) {
        // AUTHOR SIDE: validate asset before accepting as a 3D media
        // 1) s7assetType != ""
        // 2) s7assetType = "ThreeD"


        assetPath = fileReference.substring(1);
        assetNode = currentSession.getNode(fileReference);

        // check for jcr:content node
        if (assetNode.hasNode(METADATA_NODE)) {
            var assetJCRNode = assetNode.getNode(METADATA_NODE); // jcr:content

            if (assetJCRNode.hasProperty(S7_TYPE_NODE) && (assetJCRNode.getProperty(S7_TYPE_NODE).getString().equals(SCENE7_FILE_THREED))) {
                assetType = assetJCRNode.getProperty(S7_TYPE_NODE).getString();
                s7assetType = assetType;
                assetType = assetType.toLowerCase();
            }
            // lookup asset id
            if(isWCMDisabled) {
                assetID = properties["./assetID"];
                // check if this is a remote asset
                if( assetNode.hasProperty(SCENE7_FILE_PROP)) {
                    if(s7assetType.equals(SCENE7_FILE_THREED)) {
                        assetID = assetNode.getProperty(SCENE7_FILE_PROP).getString();
                    }
                }
            }
            else { //author node
                if (s7assetType == "") {
                    //non-DM has no s7assetType - reset selected assset to empty
                    assetID = "";
                }
                else {
                    // check if this is a remote asset
                    if( assetNode.hasProperty(SCENE7_FILE_PROP)) {
                        if(s7assetType.equals(SCENE7_FILE_THREED)) {
                            //CAF // assetID = assetNode.getProperty(SCENE7_FILE_PROP).getString();
                        }
                    }
                }
            }

            if(!viewerPresetPath) {
                viewerPresetPath = "";
            }
        }
    }
*/

    //Author side only to save extra parameters to be used in publish side
    if (!isWCMDisabled) {
        // always save NONE viewer preset as empty string
        if(!viewerPreset || viewerPreset == EMPTY_VP) {
            viewerPreset = "";
        }

        // CAF comment entire block
        /*
        var props = resource.adaptTo(org.apache.sling.api.resource.ModifiableValueMap);
        if (fileReference) {
            props.put("assetID", assetID);
            props.put("assetType", s7assetType);
            props.put("imageserverurl", getPublishImageServerURL(fileReference));
            props.put("s7ViewerPreset", viewerPreset);
        } else {
            // reset values for invalid asset
            props.put("fileReference", "");
            props.put("assetID", "");
            props.put("assetType", "");
            props.put("imageserverurl", "");
            props.put("s7ViewerPreset", "");
        }

        //make sure viewer is returned from delivery server if DMS7 runmode
        if(isDMS7Enabled) {
            viewerPath = getPublishImageServerURL(fileReference);
            viewerPath += s7viewerPath.replace("/etc/dam/viewers/","");
            viewerPath = viewerPath.replace("/is/image", "");
            //save viewer path
            props.put("viewerPath", viewerPath);
        }

        resource.getResourceResolver().commit();
        */
    } else {

        //Update viewer path if applicable
        if(properties["viewerPath"]) {
            s7viewerPath = properties["viewerPath"];
        }
        //for publish side we don't have runmode so we rely on fileReference not match with ID
        if (assetID != fileReference) {
            isDMS7Enabled = true;
        }
    }

    // Assume default parameters if not configured
    if (!viewerPreset || viewerPreset == EMPTY_VP) {
        viewerPreset = defaultVP; //fallback to default settings from design mode
        if (!viewerPreset || viewerPreset == EMPTY_VP) {
            viewerPreset = OOTB_DEFAULT_VP; //fallback to OOTB viewer preset'
        }
    }

    // get remote vp for remote asset
    if (viewerPreset && viewerPreset != EMPTY_VP) {
        var vpPath = viewerPreset.substring(0,viewerPreset.indexOf("|"));
        if (vpPath) {
            if (currentSession.nodeExists(vpPath)) {
                var vpNode = currentSession.getNode(vpPath);
                if(vpNode && vpNode.hasProperty(SCENE7_FILE_PROP)) {
                    viewerPresetPath = viewerPreset.replace(vpPath, "/" + vpNode.getProperty(SCENE7_FILE_PROP).getString());
                }
            }
        }
    }

    log.info("s7viewerPath: " + s7viewerPath);

    return {
        componentId: componentId,
        isDMS7Enabled: isDMS7Enabled,
        isDMEnabled: isDMEnabled,
        isWCMDisabled: isWCMDisabled,
        pageLocale: pageLocale,
        placeholder: {
            dropCSS: EDITOR_CONST.DD_TARGET,
            css: placeholderCSS,
            text: component.title
        },
        asset: {
            path: assetID,
            id: assetID,
            s7damType: assetType,
            imageserver: getImageServerURL(isWCMDisabled, assetID),
            contenturl: getContentURL(isWCMDisabled, getImageServerURL(isWCMDisabled, assetID), request.contextPath, viewerPreset, isDMS7Enabled),
            modelUrl : fileReference,
            config: viewerPresetPath,
            viewerType: "DimensionalViewer",
            viewerPath: s7viewerPath
        }
    };
});

/**
 * Get Hashcode to be used as ID .. copy from DHTML viewer sj_textloader.js
 * @param d data to get hash code
 * @return UNIX style hash code
 */
function getHashCode(d){
    if (!d || d == "")
        return 1;
    var h = 0, g = 0;
    for (var i = d.length - 1; i >= 0; i--) {
        var c = parseInt(d.charCodeAt(i));
        h = ((h << 6) & 0xfffffff) + c + (c << 14);
        if ((g = h & 0xfe00000) != 0)
            h = (h ^ (g >> 21));
    }
    return h;
};


/**
 * @param isWCMDisabled is WCM in disabled mode
 * @param imageServer image server url
 * @param contextPath
 * @param viewerPreset viewer preset string
 * @return content URL for static content (CSS, static viewer assets)
 */

function getContentURL(isWCMDisabled, imageServer, contextPath, viewerPreset, isS7Enabled){
    var contentPath = "/";

    if (isCustomPreset(viewerPreset)) {
        if (isWCMDisabled) {
            contentPath = imageServer.replace("/is/image", "/is/content");
        } else { // AUTHOR
            contentPath = contextPath + "/is/content";
        }
    }
    else { // OOTB Viewer preset
        if (isS7Enabled){
            //DMS7 case
            if (isWCMDisabled) {
                //Publish DMS7 - we got the content from publish IS
                contentPath = imageServer.replace("is/image", "is/content");
            }
            else {
                //Author DMS7 - we got the content from IS proxy
                contentPath = contextPath + "/is/content";
            }
        }
        else {
            //DM Hybrid - always get OOTB from publish AEM
            //contentPath = contextPath + "/";
            contentPath = contextPath + "/is/content";
        }
    }
    return contentPath;
};


/**
 * @return publish image server URL
 */
function getPublishImageServerURL(assetPath) {
    var productionImageServerUrl = "";
    var assetResource = resource.getResourceResolver().getResource(assetPath);
    if(assetResource) {
        // get publish server
        return sling.getService(com.day.cq.dam.api.s7dam.utils.PublishUtils).externalizeImageDeliveryAsset(assetResource, "");
    }
    return productionImageServerUrl;
};

/**
 * @param isWCMDisabled
 * @param assetPath Scene7 Asset ID
 * @return image server URL depending on WCM disabled
 */
function getImageServerURL(isWCMDisabled, assetPath){
    var imageServerURL = "";
    if (isWCMDisabled) {
        imageServerURL = properties['imageserverurl'];
    }
    else {
        imageServerURL = request.contextPath + "/is/image/";
        // get publish server
        var assetResource = resource.getResourceResolver().getResource(assetPath);
        if(assetResource) {
            // CAF //return sling.getService(com.day.cq.dam.api.s7dam.utils.PublishUtils).externalizeImageDeliveryAsset(assetResource, "");
        }
    }
    return imageServerURL;
};

/**
 * Is the viewer preset a custom preset?
 * @param viewerPreset viewer preset string
 * @return true if the preset is custom
 */
function isCustomPreset(viewerPreset){
    var presetParts = [];
    if (!viewerPreset) {
        return false;
    }
    else {
        presetParts = viewerPreset.split('|');
        if (presetParts.length > 2) {
            if (presetParts[2] == "") {
                return false;
            }
            else {
                return (presetParts[2] == "true");
            }
        }
        else {
            return false;
        }
    }
};
