// Script ini hanya menangani interaksi UI; seluruh komunikasi data ke backend dilakukan oleh controller via RestTemplate.
document.addEventListener('DOMContentLoaded', function () {
    const sidebar = document.getElementById('sidebar');
    const toggle = document.getElementById('sidebarToggle');
    let overlay = document.querySelector('.sidebar-overlay');

    if (sidebar && toggle) {
        if (!overlay) {
            overlay = document.createElement('div');
            overlay.className = 'sidebar-overlay';
            document.body.appendChild(overlay);
        }

        const openSidebar = () => {
            sidebar.classList.add('show');
            overlay.classList.add('show');
            toggle.setAttribute('aria-expanded', 'true');
        };

        const closeSidebar = (restoreFocus) => {
            sidebar.classList.remove('show');
            overlay.classList.remove('show');
            toggle.setAttribute('aria-expanded', 'false');
            if (restoreFocus) {
                toggle.focus();
            }
        };

        toggle.addEventListener('click', () => {
            if (sidebar.classList.contains('show')) {
                closeSidebar(false);
            } else {
                openSidebar();
            }
        });

        overlay.addEventListener('click', () => closeSidebar(true));

        document.addEventListener('keydown', (event) => {
            if (event.key === 'Escape' && sidebar.classList.contains('show')) {
                closeSidebar(true);
            }
        });
    }

    const collapseBtn = document.getElementById('sidebarCollapse');
    if (collapseBtn) {
        const storageKey = 'rentalMobil.sidebarCollapsed';
        const applyCollapsedState = (collapsed) => {
            document.body.classList.toggle('sidebar-collapsed', collapsed);
            collapseBtn.setAttribute('aria-expanded', String(!collapsed));
            const label = collapsed ? 'Perluas sidebar' : 'Ciutkan sidebar';
            collapseBtn.setAttribute('aria-label', label);
            collapseBtn.setAttribute('title', label);
        };

        try {
            applyCollapsedState(localStorage.getItem(storageKey) === 'true');
        } catch (e) {
            applyCollapsedState(false);
        }

        collapseBtn.addEventListener('click', () => {
            const next = !document.body.classList.contains('sidebar-collapsed');
            applyCollapsedState(next);
            try {
                localStorage.setItem(storageKey, String(next));
            } catch (e) {
                // Abaikan jika penyimpanan lokal dibatasi browser.
            }
        });
    }

    const deleteModal = document.getElementById('deleteModal');
    if (deleteModal) {
        deleteModal.addEventListener('show.bs.modal', function (event) {
            const trigger = event.relatedTarget;
            if (!trigger) {
                return;
            }
            const url = trigger.getAttribute('data-delete-url');
            const name = trigger.getAttribute('data-delete-name') || 'data ini';

            const form = document.getElementById('deleteForm');
            const label = document.getElementById('deleteItemName');
            if (form && url) {
                form.setAttribute('action', url);
            }
            if (label) {
                label.textContent = name;
            }
        });
    }

    document.querySelectorAll('.alert-auto-dismiss').forEach(function (el) {
        setTimeout(function () {
            if (window.bootstrap && bootstrap.Alert) {
                bootstrap.Alert.getOrCreateInstance(el).close();
            }
        }, 6000);
    });

    // Sinkronisasi input datalist dengan hidden ID agar nilai tetap valid pada mode tambah dan edit.
    document.querySelectorAll('.datalist-relasi').forEach(function (input) {
        const target = document.getElementById(input.getAttribute('data-target'));
        const list = document.getElementById(input.getAttribute('data-list'));
        if (!target || !list) {
            return;
        }

        const options = Array.from(list.querySelectorAll('option'));

        if (target.value) {
            const matched = options.find((opt) => opt.getAttribute('data-id') === target.value);
            if (matched) {
                input.value = matched.value;
            }
        }

        const syncValue = () => {
            const matched = options.find((opt) => opt.value === input.value);
            target.value = matched ? (matched.getAttribute('data-id') || '') : '';
            target.dispatchEvent(new Event('change'));
        };

        input.addEventListener('input', syncValue);
        input.addEventListener('change', syncValue);
    });

    // Estimasi harga hanya untuk umpan balik langsung di form; nilai final tetap dihitung di backend.
    const mobilInput = document.getElementById('mobilId');
    const mobilOptions = document.getElementById('mobilOptions');
    const tglSewa = document.getElementById('tanggalSewa');
    const tglKembali = document.getElementById('tanggalRencanaKembali');
    const estimasi = document.getElementById('estimasiTotal');
    const estimasiHari = document.getElementById('estimasiHari');

    if (mobilInput && tglSewa && tglKembali && estimasi) {
        const rupiah = new Intl.NumberFormat('id-ID');

        const getHargaMobil = () => {
            if (!mobilInput.value) {
                return 0;
            }
            if (mobilOptions) {
                const opt = mobilOptions.querySelector('option[data-id="' + mobilInput.value + '"]');
                return opt ? parseFloat(opt.getAttribute('data-harga') || '0') : 0;
            }
            return 0;
        };

        const hitungEstimasi = () => {
            const harga = getHargaMobil();

            if (!mobilInput.value || !tglSewa.value || !tglKembali.value) {
                estimasi.textContent = 'Rp 0';
                if (estimasiHari) {
                    estimasiHari.textContent = 'Pilih mobil dan tanggal terlebih dahulu';
                }
                return;
            }

            const mulai = new Date(tglSewa.value);
            const selesai = new Date(tglKembali.value);
            const hari = Math.round((selesai - mulai) / 86400000);

            if (hari <= 0) {
                estimasi.textContent = 'Tanggal tidak valid';
                estimasi.classList.add('text-danger');
                if (estimasiHari) {
                    estimasiHari.textContent = 'Tanggal rencana kembali harus setelah tanggal sewa';
                }
                return;
            }

            estimasi.classList.remove('text-danger');
            estimasi.textContent = 'Rp ' + rupiah.format(harga * hari);
            if (estimasiHari) {
                estimasiHari.textContent = harga > 0
                    ? 'Rp ' + rupiah.format(harga) + ' x ' + hari + ' hari'
                    : hari + ' hari';
            }
        };

        [mobilInput, tglSewa, tglKembali].forEach(function (el) {
            el.addEventListener('change', hitungEstimasi);
            el.addEventListener('input', hitungEstimasi);
        });
        hitungEstimasi();
    }
});
