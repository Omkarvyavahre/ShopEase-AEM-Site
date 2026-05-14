$(document).ready(function () {
    $('#caf-cbx-selectall').change(function () {
        const checked = $(this).prop('checked');
        $('.caf-cbx').prop('checked', checked);

        $('.caf-cbx').each(function () {
            const lbl = $(this).closest('label'); // Ensure proper selection of parent label
            lbl.toggle(checked); // Show or hide the label
            indivSAChanged(checked, lbl);
        });
    });
});

function indivSAChanged(checked, lbl) {
    if (checked) {
        $(lbl).addClass('persist');
        enforceLimitsForDownload_bulkactions();
        $('.caf-selectall-actions').show();
    } else {
        $(lbl).removeClass('persist');

        const anyChecked = $('.caf-cbx:checked').length > 0;

        if (!anyChecked) {
            $('.caf-selectall-actions').hide();
        } else {
            enforceLimitsForDownload_bulkactions();
        }
    }
}

function enforceLimitsForDownload_bulkactions() {
    const downloadButtonSelector = $('#caf-selectall-action-download');
    const filesCount = $('.caf-cbx:checked').length;

    let maxBytes = 0;
    let enforceMaxFilesCount = true;
    if (window.location.href.indexOf('/collectiondetails.html') !== -1) {
        enforceMaxFilesCount = false
        maxBytes = getMaxBytesForCollectionDownload();
    }
    else {
        maxBytes = getMaxBulkBytesForDownload();
    }

    let totalBytes = 0;

    $('.caf-cbx:checked').each(function () {
        const sizeSpan = $(this).closest('article').find('.caf-size');
        if (sizeSpan.length) {
            const sizeText = sizeSpan.text().trim();
            if (sizeText) {
                totalBytes += parseFileSize(sizeText);
            }
        }
    });

    enableDisableDownloadButton(
        downloadButtonSelector,
        filesCount,
        totalBytes,
        maxBytes,
        enforceMaxFilesCount);

}
