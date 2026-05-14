function isFromHomePage() {
    const homePages = [
        'en.html',
        'de.html',
        'es.html',
        'es_la',
        'fr.html',
        'it.html',
        'ja.html',
        'ko_kr.html',
        'pt_br.html',
        'zh_cn.html',
        'zh_tw.html'
    ];

    // Get the current page URL
    const currentPage = window.location.pathname;

    // Check if the current page is in the homePages array
    return homePages.some(page => currentPage.includes(`/content/asset-share-commons/${page}`));
}