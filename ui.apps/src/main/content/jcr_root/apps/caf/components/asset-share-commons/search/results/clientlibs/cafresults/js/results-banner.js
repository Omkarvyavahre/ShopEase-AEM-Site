function setResultsBanner() {

    const bannerDivClassName = 'image-search-results-banner';
    const newBannerClassName = 'new-' + bannerDivClassName;

    const $bannerDiv = $('.' + bannerDivClassName);
    const $searchBar = $('.cmp-search-search-bar');

    if ($bannerDiv.length && $searchBar.length) {
        // Remove any existing cloned banners first to prevent duplicates
        $('.' + newBannerClassName).remove();

        $bannerDiv.clone(true)
            .insertBefore($searchBar)
            .addClass(newBannerClassName)
            .removeClass(bannerDivClassName)
            .removeClass('hide');

    } else {
        const $oldBanner = $('.' + newBannerClassName);
        if ($oldBanner.length) {
            $oldBanner.remove();
        }
    }

}

$(document).ready(function() {

    setResultsBanner();

});