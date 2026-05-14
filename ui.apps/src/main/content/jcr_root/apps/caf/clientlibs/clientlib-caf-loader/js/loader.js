let caf_loader_intervalId;
let is_caf_loader_running = false;

function cyclePhrases(phrases) {

    clearInterval(caf_loader_intervalId);

    if (!phrases || phrases.length === 0) {
        phrases = [
            'Checking permissions',
            'Processing',
            'Almost there',
            'Please wait'
        ];
    }

    let phraseIndex = 1;
    const loadingText = document.getElementById('loading-text');
    if (loadingText) {
        loadingText.innerHTML = Granite.I18n.get(phrases[0]) + '...';

        caf_loader_intervalId = setInterval(() => {
            // Change the text and reset the animation
            loadingText.style.animation = 'none';
            loadingText.offsetHeight; // Trigger reflow to restart animation
            loadingText.style.animation = '';

            loadingText.textContent = Granite.I18n.get(phrases[phraseIndex]) + '...';
            phraseIndex = (phraseIndex + 1) % phrases.length;
        }, 3000); // Match the animation duration in css!
    }
}

function showCAFLoader(phrases, selector) {
    cyclePhrases(phrases);

    if (!is_caf_loader_running) {
        is_caf_loader_running = true;

        // ASC dimmer from semantic ui
        selector = selector ? selector : 'body.page';
        $(selector)
            .dimmer({closable: true})
            .dimmer('add content', '#loading-circle')
            .dimmer('show');
    }
}

function hideCAFLoader(selector) {
    selector = selector ? selector : 'body.page';

    if (is_caf_loader_running) {
        is_caf_loader_running = false;
        if ($.fn.dimmer) {
            $(selector)
                .dimmer('hide', function () {

                    // need to remove loader from page dimmer otherwise it will show in subsequent modals
                    let loaderContentElements = $(selector).find('#loading-circle');
                    if (loaderContentElements.length > 1) {
                        loaderContentElements = $(loaderContentElements).first();
                    }

                    const loaderContent = loaderContentElements.detach();
                    $(selector).append(loaderContentElements);


                    // delete 'extra' modal div that gets added
                    $('.ui.dimmer.modals.page.transition.hidden').remove();
                });
        }
    }
}