function invokeAnnouncementExpandOrCloseDLE(el) {

    const ann = getAnnouncementState(el);

    adobeDataLayer.push({
        event: 'announcement',
        announcement: {
            title: ann.title,
            action: ann.isOpen ? 'expand' : 'collapse'
        },
        location: getLocationForAnalytics($('body')).split('#')[0]
    });
}

function setAccordionLinkClicks() {
    $('.cmp-accordion__panel a').on('click', function(e) {
        invokeAnnouncementLinkClickedDLE(e);
    });
}

function getAnnouncementState(el) {

    const parent = $(el).closest('.cmp-accordion__item');
    const content = $(parent).find('.cmp-accordion__panel');
    const isOpen = $(content).hasClass('cmp-accordion__panel--expanded');

    let title = undefined;
    if ($('.cmp-accordion__item').closest('#rail').length) { // in right rail, different structure
        title = $(parent).find('.cmp-menu__item').text()?.trim() ?? undefined;
    }
    else {
        title = $(parent).find('.cmp-accordion__title').text()?.trim() ?? undefined;
    }

    return {
        parent: parent,
        title: title,
        isOpen: isOpen
    }
}

function invokeAnnouncementLinkClickedDLE(e) {

    const ann = getAnnouncementState(e.target);
    const href = $(e.target).attr('href') || undefined;

    adobeDataLayer.push({
        event: 'announcement',
        announcement: {
            title: ann.title,
            action: ann.isOpen ? 'expand' : 'collapse',
            link: href
        },
        location: getLocationForAnalytics($('body')).split('#')[0]
    });
}

$(document).ready(function() {
    setAccordionLinkClicks();
});
