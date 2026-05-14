(function () {
  "use strict";

  var FALLBACK_IMAGE = "https://placehold.co/600x400?text=Product+Image";

  function parsePrice(text) {
    var cleaned = (text || "").replace(/[^0-9.]/g, "");
    return cleaned ? parseFloat(cleaned) : 0;
  }

  function applyImageFallback(img) {
    if (!img || img.dataset.seFallbackApplied === "true") {
      return;
    }
    img.dataset.seFallbackApplied = "true";
    img.src = FALLBACK_IMAGE;
  }

  function wireImageFallbacks() {
    var images = document.querySelectorAll(".ecom-product-card img, .se-card img, .ecom-pdp__image");
    images.forEach(function (img) {
      img.addEventListener("error", function () {
        applyImageFallback(img);
      });
      if (img.complete && img.naturalWidth === 0) {
        applyImageFallback(img);
      }
    });
  }

  function buildModal(id, title, bodyHtml) {
    if (document.getElementById(id)) {
      return document.getElementById(id);
    }

    var wrapper = document.createElement("div");
    wrapper.id = id;
    wrapper.className = "se-modal";
    wrapper.innerHTML =
      '<div class="se-modal__backdrop" data-close="true"></div>' +
      '<div class="se-modal__dialog" role="dialog" aria-modal="true" aria-label="' +
      title +
      '">' +
      '<button class="se-modal__close" type="button" aria-label="Close" data-close="true">&times;</button>' +
      "<h3>" +
      title +
      "</h3>" +
      bodyHtml +
      "</div>";

    document.body.appendChild(wrapper);
    return wrapper;
  }

  function openModal(modal) {
    modal.classList.add("is-open");
  }

  function closeModal(modal) {
    modal.classList.remove("is-open");
  }

  function showDealsBanner() {
    var banner = document.getElementById("seDealsBanner");
    if (banner) {
      banner.classList.add("active");
    }
  }

  function hideDealsBanner() {
    var banner = document.getElementById("seDealsBanner");
    if (banner) {
      banner.classList.remove("active");
    }
  }

  document.addEventListener("DOMContentLoaded", function () {
    wireImageFallbacks();

    var searchForm = document.getElementById("ecom-search-form");
    var nav = document.querySelector(".se-nav");
    var heroSection = document.querySelector(".ecom-hero");
    var productsSection = document.querySelector(".ecom-products");
    var productsHeading = document.querySelector(".ecom-products__heading h2");
    var productsGrid = document.querySelector(".ecom-products__grid");
    var searchInput = document.getElementById("ecom-search-input");
    var loginButton = document.getElementById("seLoginTrigger");
    var logoutButton = document.getElementById("seLogoutTrigger");
    var userEmailDisplay = document.getElementById("seUserEmailDisplay");
    var loginModal = document.getElementById("seLoginModal");
    var loginForm = document.getElementById("seLoginForm");
    var closeLogin = document.getElementById("seCloseLogin");
    var cancelLogin = document.getElementById("seCancelLogin");
    var loginSuccessEl = document.getElementById("seLoginSuccess");
    var cards = Array.prototype.slice.call(document.querySelectorAll(".se-card"));
    var hasProductListing = !!productsSection && cards.length > 0;
    var noResultsMessage = null;

    var AUTH_EMAIL_KEY = "shopeaseUserEmail";

    function getStoredLoginEmail() {
      try {
        return (localStorage.getItem(AUTH_EMAIL_KEY) || "").trim();
      } catch (e) {
        return "";
      }
    }

    function setStoredLoginEmail(email) {
      try {
        localStorage.setItem(AUTH_EMAIL_KEY, email);
      } catch (e) {}
    }

    function clearStoredLoginEmail() {
      try {
        localStorage.removeItem(AUTH_EMAIL_KEY);
      } catch (e) {}
    }

    function resetLoginModalUi() {
      if (loginSuccessEl) {
        loginSuccessEl.hidden = true;
        loginSuccessEl.setAttribute("hidden", "hidden");
      }
      if (loginForm) {
        loginForm.style.display = "";
        loginForm.reset();
      }
    }

    function applyHeaderAuthState() {
      var email = getStoredLoginEmail();
      if (email) {
        if (loginButton) {
          loginButton.hidden = true;
          loginButton.textContent = "Login";
          loginButton.setAttribute("aria-label", "Login");
          loginButton.removeAttribute("title");
          loginButton.removeAttribute("aria-haspopup");
          loginButton.removeAttribute("aria-controls");
        }
        if (userEmailDisplay) {
          userEmailDisplay.textContent = email;
          userEmailDisplay.removeAttribute("hidden");
          userEmailDisplay.hidden = false;
          userEmailDisplay.setAttribute("title", email);
        }
        if (logoutButton) {
          logoutButton.hidden = false;
          logoutButton.setAttribute("aria-label", "Log out " + email);
        }
      } else {
        if (loginButton) {
          loginButton.hidden = false;
          loginButton.textContent = "Login";
          loginButton.setAttribute("aria-label", "Login");
          loginButton.removeAttribute("title");
          loginButton.setAttribute("aria-haspopup", "dialog");
          loginButton.setAttribute("aria-controls", "seLoginModal");
        }
        if (userEmailDisplay) {
          userEmailDisplay.textContent = "";
          userEmailDisplay.hidden = true;
          userEmailDisplay.setAttribute("hidden", "hidden");
          userEmailDisplay.removeAttribute("title");
        }
        if (logoutButton) {
          logoutButton.hidden = true;
          logoutButton.removeAttribute("aria-label");
        }
      }
    }

    applyHeaderAuthState();

    if (heroSection) {
      heroSection.id = "homeSection";
    }
    if (productsSection) {
      productsSection.id = "productsSection";
    }

    if (hasProductListing) {
      if (productsGrid) {
        noResultsMessage = document.createElement("p");
        noResultsMessage.className = "se-no-results";
        noResultsMessage.textContent = "No products found. Try another search.";
        noResultsMessage.hidden = true;
        productsGrid.insertAdjacentElement("afterend", noResultsMessage);
      }

      cards.forEach(function (card) {
        var categoryEl = card.querySelector(".ecom-product-card__category");
        var priceEl = card.querySelector(".ecom-product-card__price");
        if (!card.dataset.category && categoryEl) {
          card.dataset.category = categoryEl.textContent.trim().toLowerCase();
        }
        if (!card.dataset.price && priceEl) {
          card.dataset.price = String(parsePrice(priceEl.textContent));
        }
        if (!card.dataset.name) {
          card.dataset.name = (card.querySelector("h3") || { textContent: "" }).textContent.trim();
        }
        if (!card.dataset.discount) {
          card.dataset.discount = "0";
        }
        card.dataset.category = (card.dataset.category || "").toLowerCase();
      });
    }

    var state = {
      category: "all",
      dealsOnly: false,
      search: ""
    };

    function updateActive(linkEl) {
      if (!nav) {
        return;
      }
      nav.querySelectorAll("a").forEach(function (anchor) {
        anchor.classList.remove("active");
      });
      if (linkEl) {
        linkEl.classList.add("active");
      }
    }

    function applyFilters() {
      if (!hasProductListing) {
        return 0;
      }

      var visibleCount = 0;
      cards.forEach(function (card) {
        var cardCategory = card.dataset.category;
        var cardDiscount = parseFloat(card.dataset.discount || "0");
        var title = (card.querySelector("h3") || { textContent: "" }).textContent.toLowerCase();

        var categoryMatches = state.category === "all" || cardCategory === state.category;
        var dealsMatches = !state.dealsOnly || cardDiscount > 0;
        var searchMatches =
          !state.search ||
          title.indexOf(state.search) > -1 ||
          cardCategory.indexOf(state.search) > -1;

        if (categoryMatches && dealsMatches && searchMatches) {
          card.style.display = "";
          visibleCount += 1;
        } else {
          card.style.display = "none";
        }
      });

      if (productsHeading) {
        if (state.dealsOnly) {
          productsHeading.textContent = "Today's Deals";
        } else if (state.category !== "all") {
          productsHeading.textContent = state.category.charAt(0).toUpperCase() + state.category.slice(1) + " Products";
        } else {
          productsHeading.textContent = "Trending Products";
        }
      }

      if (noResultsMessage) {
        noResultsMessage.hidden = visibleCount > 0;
      }

      return visibleCount;
    }

    function scrollToProducts() {
      if (productsSection) {
        productsSection.scrollIntoView({ behavior: "smooth", block: "start" });
      }
    }

    function handleSearch() {
      if (!searchInput) {
        return;
      }
      state.search = searchInput.value.trim().toLowerCase();
      if (hasProductListing) {
        applyFilters();
        scrollToProducts();
        return;
      }
      if (state.search) {
        window.location.href = "/content/practice/us/en/shopease.search.html?q=" + encodeURIComponent(state.search);
      }
    }

    if (searchForm) {
      searchForm.addEventListener("submit", function (event) {
        event.preventDefault();
        handleSearch();
      });
    }

    if (searchInput) {
      searchInput.addEventListener("input", function () {
        if (!hasProductListing) {
          return;
        }
        state.search = searchInput.value.trim().toLowerCase();
        applyFilters();
      });

      searchInput.addEventListener("keydown", function (event) {
        if (event.key === "Enter") {
          event.preventDefault();
          handleSearch();
        }
      });
    }

    var contactModal = buildModal(
      "seContactModal",
      "Contact ShopEase",
      '<form id="seContactForm" class="se-form">' +
        '<label>Name<input type="text" required /></label>' +
        '<label>Email<input type="email" required /></label>' +
        '<label>Message<textarea rows="4" required></textarea></label>' +
        '<button type="submit">Submit</button>' +
      "</form>"
    );

    if (loginButton && loginModal) {
      loginButton.addEventListener("click", function () {
        if (getStoredLoginEmail()) {
          return;
        }
        resetLoginModalUi();
        openModal(loginModal);
        loginModal.setAttribute("aria-hidden", "false");
      });
    }

    if (logoutButton) {
      logoutButton.addEventListener("click", function () {
        clearStoredLoginEmail();
        applyHeaderAuthState();
        if (loginModal) {
          closeModal(loginModal);
          loginModal.setAttribute("aria-hidden", "true");
        }
        resetLoginModalUi();
      });
    }

    var contactForm = contactModal.querySelector("#seContactForm");
    if (contactForm) {
      contactForm.addEventListener("submit", function (event) {
        event.preventDefault();
        window.alert("Thank you for contacting ShopEase!");
        closeModal(contactModal);
      });
    }

    if (loginForm) {
      loginForm.addEventListener("submit", function (event) {
        event.preventDefault();
        var emailInput = document.getElementById("seLoginUser");
        var passInput = document.getElementById("seLoginPassword");
        var email = emailInput && emailInput.value.trim();
        var pass = passInput && passInput.value;
        if (!email || !pass) {
          return;
        }
        if (loginSuccessEl) {
          loginSuccessEl.removeAttribute("hidden");
          loginSuccessEl.hidden = false;
        }
        loginForm.style.display = "none";
        window.setTimeout(function () {
          setStoredLoginEmail(email);
          applyHeaderAuthState();
          if (loginModal) {
            closeModal(loginModal);
            loginModal.setAttribute("aria-hidden", "true");
          }
          resetLoginModalUi();
        }, 900);
      });
    }

    if (closeLogin && loginModal) {
      closeLogin.addEventListener("click", function () {
        closeModal(loginModal);
        loginModal.setAttribute("aria-hidden", "true");
        resetLoginModalUi();
      });
    }

    if (cancelLogin && loginModal) {
      cancelLogin.addEventListener("click", function () {
        closeModal(loginModal);
        loginModal.setAttribute("aria-hidden", "true");
        resetLoginModalUi();
      });
    }

    [loginModal, contactModal].forEach(function (modal) {
      if (!modal) {
        return;
      }
      modal.addEventListener("click", function (event) {
        var target = event.target;
        if (target === modal || (target && target.getAttribute("data-close") === "true")) {
          closeModal(modal);
          if (modal === loginModal) {
            modal.setAttribute("aria-hidden", "true");
            resetLoginModalUi();
          }
        }
      });
    });

    document.addEventListener("keydown", function (event) {
      if (event.key === "Escape") {
        if (loginModal) {
          closeModal(loginModal);
          loginModal.setAttribute("aria-hidden", "true");
          resetLoginModalUi();
        }
        closeModal(contactModal);
      }
    });

    if (nav) {
      var dropdown = nav.querySelector(".se-dropdown");
      var dropdownToggle = dropdown ? dropdown.querySelector(".se-dropdown__toggle") : null;
      var dropdownMenu = dropdown ? dropdown.querySelector(".se-dropdown-menu") : null;

      if (dropdownToggle && dropdownMenu) {
        dropdownToggle.addEventListener("click", function () {
          var isOpen = dropdown.classList.toggle("is-open");
          dropdownToggle.setAttribute("aria-expanded", isOpen ? "true" : "false");
        });
      }

      nav.querySelectorAll("a[data-action]").forEach(function (link) {
        link.addEventListener("click", function (event) {
          var action = link.getAttribute("data-action");
          if (action === "contact") {
            event.preventDefault();
            openModal(contactModal);
            updateActive(link);
            return;
          }

          if (!hasProductListing) {
            return;
          }

          event.preventDefault();
          if (action === "home") {
            state.category = "all";
            state.dealsOnly = false;
            hideDealsBanner();
            applyFilters();
            if (heroSection) {
              heroSection.scrollIntoView({ behavior: "smooth", block: "start" });
            }
            updateActive(link);
            return;
          }

          if (action === "shop") {
            state.category = "all";
            state.dealsOnly = false;
            hideDealsBanner();
            applyFilters();
            scrollToProducts();
            updateActive(link);
            return;
          }

          if (action === "deals") {
            state.category = "all";
            state.dealsOnly = true;
            applyFilters();
            scrollToProducts();
            showDealsBanner();
            updateActive(link);
          }
        });
      });

      if (hasProductListing) {
        nav.querySelectorAll(".se-dropdown-menu a[data-category]").forEach(function (link) {
          link.addEventListener("click", function (event) {
            event.preventDefault();
            state.category = link.dataset.category || "all";
            state.dealsOnly = false;
            hideDealsBanner();
            applyFilters();
            scrollToProducts();
            if (dropdown) {
              dropdown.classList.remove("is-open");
            }
            if (dropdownToggle) {
              dropdownToggle.setAttribute("aria-expanded", "false");
            }
            updateActive(nav.querySelector('a[data-action="shop"]'));
          });
        });
      }
    }

    var cart = JSON.parse(localStorage.getItem("shopeaseCart")) || [];
    var cartCount = document.getElementById("seCartCount");
    var cartIcon = document.getElementById("seCartIcon");
    var cartModal = document.getElementById("seCartModal");
    var closeCart = document.getElementById("seCloseCart");
    var cartItems = document.getElementById("seCartItems");
    var cartTotal = document.getElementById("seCartTotal");
    var clearCart = document.getElementById("seClearCart");

    function saveCart() {
      localStorage.setItem("shopeaseCart", JSON.stringify(cart));
    }

    function updateCart() {
      if (!cartCount || !cartItems || !cartTotal) {
        return;
      }

      var totalQty = cart.reduce(function (sum, item) {
        return sum + item.qty;
      }, 0);
      cartCount.textContent = String(totalQty);

      cartItems.innerHTML = "";

      if (cart.length === 0) {
        cartItems.innerHTML = '<p class="se-empty-cart">Your cart is empty.</p>';
        cartTotal.textContent = "0.00";
        return;
      }

      var total = 0;
      cart.forEach(function (item, index) {
        total += item.price * item.qty;

        var row = document.createElement("div");
        row.className = "se-cart-row";
        row.innerHTML =
          '<img src="' +
          (item.image || FALLBACK_IMAGE) +
          '" alt="' +
          item.name +
          '">' +
          '<div class="se-cart-info">' +
          "<h4>" +
          item.name +
          "</h4>" +
          "<p>" +
          (item.category || "ShopEase Item") +
          "</p>" +
          "</div>" +
          '<span class="se-cart-qty">' +
          item.qty +
          "</span>" +
          '<span class="se-cart-price">$' +
          (item.price * item.qty).toFixed(2) +
          "</span>" +
          "<button class='se-remove-cart' data-index='" +
          index +
          "'>Remove</button>";

        cartItems.appendChild(row);
      });

      cartTotal.textContent = total.toFixed(2);

      document.querySelectorAll(".se-remove-cart").forEach(function (btn) {
        btn.addEventListener("click", function () {
          var index = parseInt(btn.getAttribute("data-index"), 10);
          cart.splice(index, 1);
          saveCart();
          updateCart();
        });
      });
    }

    document.querySelectorAll(".se-add-cart").forEach(function (button) {
      button.addEventListener("click", function () {
        var card = button.closest(".se-card");
        var name = "";
        var price = NaN;
        var discount = 0;
        var category = "shop item";
        var image = "";

        if (card) {
          name = card.dataset.name;
          price = parseFloat(card.dataset.price);
          discount = parseFloat(card.dataset.discount || "0");
          category = card.dataset.category || category;
          var imageEl = card.querySelector("img");
          if (imageEl) {
            image = imageEl.getAttribute("src") || FALLBACK_IMAGE;
          }
        } else if (button.dataset.name) {
          name = button.dataset.name;
          price = parseFloat(button.dataset.price);
          discount = parseFloat(button.dataset.discount || "0");
          category = button.dataset.category || category;
          var pdpImg = document.querySelector(".ecom-pdp__image");
          if (pdpImg) {
            image = pdpImg.getAttribute("src") || FALLBACK_IMAGE;
          }
        }

        if (!name || isNaN(price)) {
          return;
        }

        var finalPrice = price;
        if (discount > 0) {
          finalPrice = parseFloat((price - (price * discount / 100)).toFixed(2));
        }

        var existing = cart.find(function (item) {
          return item.name === name;
        });

        if (existing) {
          existing.qty += 1;
          if (!existing.image && image) {
            existing.image = image;
          }
        } else {
          cart.push({
            name: name,
            price: finalPrice,
            category: category,
            image: image || FALLBACK_IMAGE,
            qty: 1
          });
        }

        saveCart();
        updateCart();

        button.textContent = "Added";
        setTimeout(function () {
          button.textContent = "Add to Cart";
        }, 1000);
      });
    });

    if (cartIcon && cartModal) {
      cartIcon.addEventListener("click", function (e) {
        e.preventDefault();
        updateCart();
        cartModal.classList.add("se-modal-open");
      });
    }

    if (closeCart && cartModal) {
      closeCart.addEventListener("click", function () {
        cartModal.classList.remove("se-modal-open");
      });
    }

    if (clearCart) {
      clearCart.addEventListener("click", function () {
        cart = [];
        saveCart();
        updateCart();
      });
    }

    if (cartModal) {
      cartModal.addEventListener("click", function (event) {
        if (event.target === cartModal) {
          cartModal.classList.remove("se-modal-open");
        }
      });
    }

    updateCart();
    if (hasProductListing) {
      applyFilters();
    }
  });
})();
