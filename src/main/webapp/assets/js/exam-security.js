document.addEventListener("DOMContentLoaded", function () {
    const MAX_ALLOWED_VIOLATIONS = 3; // Qua 3 lan = tu dong nop o lan thu 4
    const fullscreenOverlay = document.getElementById("fullscreenOverlay");
    const fullscreenTitle = document.getElementById("fullscreenOverlayTitle");
    const fullscreenDescription = document.getElementById("fullscreenOverlayDescription");
    const enterFullscreenBtn = document.getElementById("enterFullscreenBtn");
    const violationIndicator = document.getElementById("violationIndicator");
    const violationToast = document.getElementById("violationToast");
    const attemptIdInput = document.querySelector('#examForm input[name="attemptId"]');

    // sessionStorage giu so vi pham khi tai lai trang trong cung mot tab.
    // Neu can chong gian lan that su, can dong bo bo dem va xu ly nop bai o server.
    const storageKey = attemptIdInput
        ? "online-exam-violations-" + attemptIdInput.value
        : null;

    function loadViolationCount() {
        if (!storageKey) return 0;
        try {
            const stored = Number(window.sessionStorage.getItem(storageKey));
            return Number.isInteger(stored) && stored >= 0 ? stored : 0;
        } catch (_) {
            return 0;
        }
    }

    let examStarted = false;
    let submissionInProgress = window.examSubmissionInProgress === true;
    let violationCount = loadViolationCount();
    let navigationIncidentOpen = false;
    let lastShortcutViolationTime = 0;
    let pendingBlurTimer = null;
    let toastTimer = null;

    function updateViolationIndicator() {
        if (!violationIndicator) return;
        violationIndicator.textContent =
            "Vi phạm: " + violationCount + "/" + MAX_ALLOWED_VIOLATIONS;
        violationIndicator.classList.toggle("exam-violation-danger", violationCount >= MAX_ALLOWED_VIOLATIONS);
    }

    function hideToast() {
        if (toastTimer !== null) clearTimeout(toastTimer);
        toastTimer = null;
        if (violationToast) violationToast.hidden = true;
    }

    function showToast(message) {
        if (!violationToast) return;
        violationToast.textContent = message;
        violationToast.hidden = false;
        if (toastTimer !== null) clearTimeout(toastTimer);
        toastTimer = setTimeout(function () {
            violationToast.hidden = true;
            toastTimer = null;
        }, 4500);
    }

    function showFullscreenRecovery() {
        if (submissionInProgress || document.fullscreenElement) return;
        if (fullscreenTitle) fullscreenTitle.textContent = "Bạn đã rời chế độ toàn màn hình";
        if (fullscreenDescription) {
            fullscreenDescription.textContent =
                "Đã ghi nhận " + violationCount + "/" + MAX_ALLOWED_VIOLATIONS +
                " lần vi phạm. Nhấn nút bên dưới để trở lại toàn màn hình và tiếp tục bài thi.";
        }
        if (enterFullscreenBtn) enterFullscreenBtn.textContent = "Trở lại toàn màn hình";
        // Hien lai overlay: ban cu chi an overlay luc bat dau thi, khong hien lai sau khi thoat.
        if (fullscreenOverlay) fullscreenOverlay.style.display = "flex";
        const modal = document.getElementById("submitConfirmModal");
        if (modal && !modal.hidden) modal.hidden = true;
    }

    function hideFullscreenRecovery() {
        if (fullscreenOverlay) fullscreenOverlay.style.display = "none";
    }

    function clearBlurTimer() {
        if (pendingBlurTimer !== null) clearTimeout(pendingBlurTimer);
        pendingBlurTimer = null;
    }

    // Chi ket thuc mot su co chuyen tab/thoat fullscreen sau khi tab da hien
    // thi VA dang o che do fullscreen. Tranh dem trung blur + visibility + fullscreenchange.
    function finishNavigationIncidentIfRecovered() {
        if (!document.hidden && document.fullscreenElement && document.hasFocus()) {
            navigationIncidentOpen = false;
        }
    }

    window.ExamSecurity = {
        beginSubmission: function () {
            if (submissionInProgress) return false;
            submissionInProgress = true;
            window.examSubmissionInProgress = true;
            examStarted = false;
            clearBlurTimer();
            hideToast();
            hideFullscreenRecovery();
            return true;
        },
        isSubmitting: function () {
            return submissionInProgress;
        }
    };

    // navigation=true: cac event cua cung mot lan roi trang chi tinh 1 vi pham.
    // navigation=false: dung cho phim tat bi cam, co debounce rieng.
    function recordViolation(message, navigation = true) {
        if (!examStarted || submissionInProgress) return false;
        if (navigation) {
            if (navigationIncidentOpen) return false;
            navigationIncidentOpen = true;
        } else {
            const now = Date.now();
            if (now - lastShortcutViolationTime < 1500) return false;
            lastShortcutViolationTime = now;
        }

        violationCount++;
        updateViolationIndicator();
        if (storageKey) {
            try { window.sessionStorage.setItem(storageKey, String(violationCount)); }
            catch (_) { /* Luu tru co the bi chan; van theo doi trong bo nho. */ }
        }

        console.warn("Vi phạm thi:", message, "Tổng số:", violationCount);
        if (violationCount > MAX_ALLOWED_VIOLATIONS) {
            showToast("Đã vượt quá 3 lần vi phạm. Hệ thống tự động nộp bài!");
            // Khong hien confirm()/alert(): nop ngay, khong phat sinh su kien fullscreen.
            window.submitExamOnce();
            return true;
        }

        showToast("Cảnh báo (" + violationCount + "/" + MAX_ALLOWED_VIOLATIONS + "): " + message);
        return true;
    }

    function startExamMonitoring() {
        if (submissionInProgress || !document.fullscreenElement) return false;
        examStarted = true;
        hideFullscreenRecovery();
        finishNavigationIncidentIfRecovered();
        return true;
    }

    updateViolationIndicator();

    if (enterFullscreenBtn) {
        enterFullscreenBtn.addEventListener("click", async function () {
            if (submissionInProgress) return;
            try {
                if (!document.fullscreenElement) {
                    // requestFullscreen bat buoc xuat phat tu tuong tac cua nguoi dung.
                    await document.documentElement.requestFullscreen();
                }
                if (document.fullscreenElement) {
                    startExamMonitoring();
                    navigationIncidentOpen = false;
                    hideFullscreenRecovery();
                    hideToast();
                }
            } catch (error) {
                console.error("Không thể bật fullscreen:", error);
                showToast("Không thể bật toàn màn hình. Hãy nhấn thử lại.");
                showFullscreenRecovery();
            }
        });
    }

    // Neu trang duoc tai lai voi bo dem da vuot nguong thi khong cho tiep tuc.
    if (violationCount > MAX_ALLOWED_VIOLATIONS && !submissionInProgress) {
        window.submitExamOnce();
    }

    // ==========================================
    // 3. KIỂM SOÁT BÀN PHÍM
    // ==========================================

    document.addEventListener("keydown", function (e) {

        if (!examStarted || submissionInProgress) return;

        // Khi da thoat fullscreen, cho phep dung Tab/Enter/Space de nhan nut tro lai.
        if (!document.fullscreenElement && ["Tab", "Enter", " "].includes(e.key)) return;

        // Cho phép điều khiển hộp thoại nộp bài bằng bàn phím,
        // nhưng vẫn kiểm tra các tổ hợp phím bị cấm ở bên dưới.
        const submitModal = document.getElementById("submitConfirmModal");
        if (submitModal && !submitModal.hidden) {
            if (e.key === "Escape") {
                e.preventDefault();
                window.cancelExamSubmission();
                return;
            }
            if (["Tab", "Enter", " "].includes(e.key)) return;
        }

        const isAnswerInput =
            e.target.classList.contains("short-answer-input");

        // Chặn các phím tắt thông dụng
        const blockedShortcut =
            e.key === "F12" ||
            (e.ctrlKey && ["u", "s", "p", "c", "v", "x", "a"].includes(e.key.toLowerCase())) ||
            (e.ctrlKey && e.shiftKey && ["i", "j", "c"].includes(e.key.toLowerCase())) ||
            (e.altKey && ["ArrowLeft", "ArrowRight"].includes(e.key));

        if (blockedShortcut) {
            e.preventDefault();
            recordViolation("Phát hiện sử dụng phím tắt không được phép!", false);
            return;
        }

        // Nếu không phải ô trả lời ngắn thì khóa phím
        if (!isAnswerInput) {
            e.preventDefault();
            return;
        }

        // Trong ô trả lời: cho phép phím xóa, điều hướng và thao tác cơ bản
        const allowedKeys = [
            "Backspace",
            "Delete",
            "ArrowLeft",
            "ArrowRight",
            "Home",
            "End",
            "Tab"
        ];

        if (allowedKeys.includes(e.key)) {
            return;
        }

        // Chặn Space
        if (e.key === " ") {
            e.preventDefault();
            return;
        }

        // Cho phép chữ cái, chữ số và dấu chấm
        if (!/^[a-zA-Z0-9.]$/.test(e.key)) {
            e.preventDefault();
        }

        // Không cho nhập nhiều hơn một dấu chấm
        if (e.key === "." && e.target.value.includes(".")) {
            e.preventDefault();
        }
    });


    // ==========================================
    // 4. KIỂM SOÁT DỮ LIỆU NHẬP
    // ==========================================

    document.querySelectorAll(".short-answer-input").forEach(input => {

        // Lọc dữ liệu, kể cả khi dán hoặc nhập bằng cách khác
        input.addEventListener("input", function () {

            let value = this.value;

            // Chỉ giữ chữ cái, chữ số và dấu chấm
            value = value.replace(/[^a-zA-Z0-9.]/g, "");

            // Chỉ cho phép một dấu chấm
            let parts = value.split(".");

            if (parts.length > 2) {
                value = parts[0] + "." + parts.slice(1).join("");
            }

            // Giới hạn tối đa 4 ký tự
            value = value.slice(0, 4);

            this.value = value;
        });

        // Chặn dán
        input.addEventListener("paste", function (e) {
            e.preventDefault();
        });
    });


    // ==========================================
    // 5. CHẶN CHUỘT PHẢI, COPY, CUT, PASTE
    // ==========================================

    document.addEventListener("contextmenu", function (e) {
        if (examStarted) {
            e.preventDefault();
        }
    });

    ["copy", "cut", "paste", "dragstart"].forEach(eventName => {

        document.addEventListener(eventName, function (e) {
            if (examStarted) {
                e.preventDefault();
            }
        });

    });


    // ==========================================
    // 6. CHẶN BÔI ĐEN NỘI DUNG
    // ==========================================

    document.addEventListener("selectstart", function (e) {

        if (
            examStarted &&
            !e.target.classList.contains("short-answer-input")
        ) {
            e.preventDefault();
        }

    });


    // ==========================================
    // 7. PHÁT HIỆN CHUYỂN TAB / RỜI CỬA SỔ
    // ==========================================

    document.addEventListener("visibilitychange", function () {
        if (!examStarted || submissionInProgress) return;
        if (document.hidden) {
            recordViolation("Bạn đã chuyển sang tab khác!");
        } else if (!document.fullscreenElement) {
            showFullscreenRecovery();
        } else {
            finishNavigationIncidentIfRecovered();
        }
    });

    window.addEventListener("blur", function () {
        if (!examStarted || submissionInProgress) return;
        clearBlurTimer();
        // Tab switch thuong phat blur truoc visibilitychange. Cho visibilitychange
        // uu tien de khong dem hai lan cho mot thao tac.
        pendingBlurTimer = setTimeout(function () {
            pendingBlurTimer = null;
            if (!document.hidden && examStarted && !submissionInProgress) {
                recordViolation("Bạn đã rời khỏi cửa sổ làm bài!");
                if (!document.fullscreenElement) showFullscreenRecovery();
            }
        }, 200);
    });

    window.addEventListener("focus", function () {
        clearBlurTimer();
        if (!examStarted || submissionInProgress || document.hidden) return;
        if (!document.fullscreenElement) {
            showFullscreenRecovery();
        } else {
            finishNavigationIncidentIfRecovered();
        }
    });

    // ==========================================
    // 8. PHÁT HIỆN THOÁT FULLSCREEN
    // ==========================================

    document.addEventListener("fullscreenchange", function () {
        if (submissionInProgress) return;

        if (document.fullscreenElement) {
            startExamMonitoring();
            return;
        }

        if (!examStarted) return; // Chua bat dau thi, khong phai vi pham.
        recordViolation("Bạn đã thoát chế độ toàn màn hình!");
        if (!submissionInProgress) showFullscreenRecovery();
    });
});
