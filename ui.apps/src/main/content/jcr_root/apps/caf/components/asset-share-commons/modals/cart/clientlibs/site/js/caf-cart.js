
const cartAssetBytesSelector = '.cart-asset-bytes';
const cartDownloadButtonSelector = '.caf-cart-download-button';
const cartFilesCountDataSelector = 'asset-share-count';
const cartTotalBytesDataSelector = 'asset-share-totalbytes';

function setTotalBytes() {
    let totalBytes = 0;

    // Iterate through each element with the class "total-bytes"
    $(cartAssetBytesSelector).each(function () {
        // Parse the content as an integer and add it to the total
        totalBytes += parseInt($(this).text(), 10) || 0;
    });

    $(cartDownloadButtonSelector).attr(`data-${cartTotalBytesDataSelector}`, totalBytes);
}

function enforceLimitsForDownload_cart() {
    const filesCount = $(cartDownloadButtonSelector).data(cartFilesCountDataSelector);
    const totalBytes = $(cartDownloadButtonSelector).data(cartTotalBytesDataSelector);

    enableDisableDownloadButton(
        cartDownloadButtonSelector,
        filesCount,
        totalBytes,
        getMaxBytesForCartDownload(),
        false);
}

function cart_check_download_button() {
    setTotalBytes();
    enforceLimitsForDownload_cart();
}
let caf_cart_loader_intervalId;
let is_caf_cart_loader_running = false;

function cart_cyclePhrases(phrases) {

    clearInterval(caf_cart_loader_intervalId);

    if (!phrases || phrases.length === 0) {
        phrases = [
            'Checking permissions',
            'Processing',
            'Almost there',
            'Please wait'
        ];
    }

    let phraseIndex = 1;
    const loadingText = document.getElementById('cart-loading-text');
    loadingText.innerHTML = phrases[0];

    caf_cart_loader_intervalId = setInterval(() => {
        // Change the text and reset the animation
        loadingText.style.animation = 'none';
        loadingText.offsetHeight; // Trigger reflow to restart animation
        loadingText.style.animation = '';

        loadingText.textContent = phrases[phraseIndex];
        phraseIndex = (phraseIndex + 1) % phrases.length;
    }, 3000); // Match the animation duration in css!
}

function showCAFLoader_cart() {
    $(".cmp-modal-cart").on("click", $('.caf-cart-download'), function() {

        cart_cyclePhrases();

        if (!is_caf_cart_loader_running) {
            is_caf_cart_loader_running = true;

            // ASC dimmer from semantic ui
            $('.cmp-modal-cart')
                .dimmer({closable: true})
                .dimmer('add content', '#cart-loading-circle')
                .dimmer('show');
        }
    });
}
