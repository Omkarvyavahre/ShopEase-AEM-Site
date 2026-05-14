$(document).ready(function () {
    const $dlDiv = $('#datalayer-base');
    const dlPageName = $dlDiv.data('datalayer-pagename');
    const dlLang = cafGetLocale();
    const dlPageUrl = $dlDiv.data('datalayer-page-url');
    const dlLoginStatus = $dlDiv.data('datalayer-login-status');
    const dlPageUri = $dlDiv.data('datalayer-page-uri');
    let pageObject = getPageTypeAndCategory(dlPageUri);
    const pageType = pageObject?.[0] ?? undefined;
    const category = pageObject?.[1] ?? undefined;

    adobeDataLayer.push({
        event: "pageView",
        page: {
            pageName: dlPageName,
            pageType: pageType,
            category: category,
            language: dlLang,
            pageURL: dlPageUrl,
            loginStatus: dlLoginStatus
        }
    });

    /**
     * Determines the page type based on the given page URI.
     * @param {string} pageUri - The URI of the page.
     * @returns {string} - The determined page type.
     */
    function getPageTypeAndCategory(pageUri) {
        // Extract the first segment containing `.html` from the URI
        const match = pageUri.match(/\/([^/]*\.html)/);
        const pageFilename = match ? match[1] : '';

        // Map of filenames to page types
        const pagesMap = {
            'en.html': [ 'home', 'assets' ],
            'de.html': [ 'home', 'assets' ],
            'es.html': [ 'home', 'assets' ],
            'es_la.html': [ 'home', 'assets' ],
            'fr.html': [ 'home', 'assets' ],
            'it.html': [ 'home', 'assets' ],
            'ja.html': [ 'home', 'assets' ],
            'ko_kr.html': [ 'home', 'assets' ],
            'pt_br.html': [ 'home', 'assets' ],
            'zh_cn.html': [ 'home', 'assets' ],
            'zh_tw.html': [ 'home', 'assets' ],
            'admin-tools.html': [ 'admin-tools', 'admin-tools' ],
            'announcements.html': [ 'announcements-list', 'announcement' ],
            'collections.html': [ 'collections', 'assets' ],
            'details.html': [ 'asset-details', 'assets' ],
            'downloads.html': [ 'downloads', 'assets' ],
            'help.html': [ 'help', 'help' ],
            'login.html': [ 'login', 'login' ],
            'my-preferences.html': [ 'preferences', 'preferences' ],
            'search.html': [ 'search', 'assets' ]
        };

        // Determine the page type or default to 'other'
        let pageType = pagesMap?.[pageFilename]?.[0] ?? 'other';
        let category = pagesMap?.[pageFilename]?.[1] ?? 'other';

        // Handle special cases
        if (pageType === 'other') {
            if (window.location.pathname.indexOf('/announcements/') !== -1) {
                pageType = 'announcement';
                category = 'announcement';
            } else if (pageUri.indexOf('/details/' + pageFilename) !== -1) {
                pageType = "asset-details";
                category = 'assets';
            }
        }

        return [pageType, category]
    }
});
