package com.rentalmobil.backend.service;

import com.rentalmobil.backend.dto.PenyewaanRequest;
import com.rentalmobil.backend.dto.PenyewaanResponse;
import com.rentalmobil.backend.entity.Karyawan;
import com.rentalmobil.backend.entity.Mobil;
import com.rentalmobil.backend.entity.Pelanggan;
import com.rentalmobil.backend.entity.Penyewaan;
import com.rentalmobil.backend.entity.StatusMobil;
import com.rentalmobil.backend.exception.BusinessException;
import com.rentalmobil.backend.exception.ResourceNotFoundException;
import com.rentalmobil.backend.repository.PengembalianRepository;
import com.rentalmobil.backend.repository.PenyewaanRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Service transaksi Penyewaan.
 *
 * Aturan bisnis utama:
 * 1. Nomor penyewaan dibuat otomatis: SVY-yyyyMMdd-0001
 * 2. Total harga dihitung otomatis: hargaSewa mobil x jumlah hari
 * 3. Mobil hanya bisa disewa jika statusnya TERSEDIA
 * 4. Setelah berhasil disewa, status mobil berubah menjadi DISEWA
 * 5. Penyewaan yang sudah dikembalikan tidak bisa diubah / dihapus
 */
@Service
@Transactional(readOnly = true)
public class PenyewaanService {

    private final PenyewaanRepository penyewaanRepository;
    private final PengembalianRepository pengembalianRepository;
    private final MobilService mobilService;
    private final PelangganService pelangganService;
    private final KaryawanService karyawanService;

    public PenyewaanService(PenyewaanRepository penyewaanRepository,
                            PengembalianRepository pengembalianRepository,
                            MobilService mobilService,
                            PelangganService pelangganService,
                            KaryawanService karyawanService) {
        this.penyewaanRepository = penyewaanRepository;
        this.pengembalianRepository = pengembalianRepository;
        this.mobilService = mobilService;
        this.pelangganService = pelangganService;
        this.karyawanService = karyawanService;
    }

    public List<PenyewaanResponse> findAll() {
        return penyewaanRepository.findAllByOrderByIdPenyewaanDesc()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public PenyewaanResponse findById(Long id) {
        return toResponse(getEntity(id));
    }

    @Transactional
    public PenyewaanResponse create(PenyewaanRequest request) {
        Mobil mobil = mobilService.getEntity(request.getMobilId());
        Pelanggan pelanggan = pelangganService.getEntity(request.getPelangganId());
        Karyawan karyawan = karyawanService.getEntity(request.getKaryawanId());

        validateTanggal(request.getTanggalSewa(), request.getTanggalRencanaKembali());
        ensureMobilTersedia(mobil);

        Penyewaan penyewaan = new Penyewaan();
        penyewaan.setNomorPenyewaan(generateNomor());
        penyewaan.setTanggalSewa(request.getTanggalSewa());
        penyewaan.setTanggalRencanaKembali(request.getTanggalRencanaKembali());
        penyewaan.setTotalHarga(hitungTotal(mobil, request.getTanggalSewa(), request.getTanggalRencanaKembali()));
        penyewaan.setMobil(mobil);
        penyewaan.setPelanggan(pelanggan);
        penyewaan.setKaryawan(karyawan);

        mobil.setStatus(StatusMobil.DISEWA);

        return toResponse(penyewaanRepository.save(penyewaan));
    }

    @Transactional
    public PenyewaanResponse update(Long id, PenyewaanRequest request) {
        Penyewaan penyewaan = getEntity(id);

        if (pengembalianRepository.existsByPenyewaanIdPenyewaan(id)) {
            throw new BusinessException("Penyewaan " + penyewaan.getNomorPenyewaan()
                    + " sudah dikembalikan sehingga tidak dapat diubah");
        }

        Mobil mobilBaru = mobilService.getEntity(request.getMobilId());
        Pelanggan pelanggan = pelangganService.getEntity(request.getPelangganId());
        Karyawan karyawan = karyawanService.getEntity(request.getKaryawanId());

        validateTanggal(request.getTanggalSewa(), request.getTanggalRencanaKembali());

        Mobil mobilLama = penyewaan.getMobil();
        boolean gantiMobil = !mobilLama.getIdMobil().equals(mobilBaru.getIdMobil());

        if (gantiMobil) {
            ensureMobilTersedia(mobilBaru);
            mobilLama.setStatus(StatusMobil.TERSEDIA);
            mobilBaru.setStatus(StatusMobil.DISEWA);
            penyewaan.setMobil(mobilBaru);
        }

        penyewaan.setPelanggan(pelanggan);
        penyewaan.setKaryawan(karyawan);
        penyewaan.setTanggalSewa(request.getTanggalSewa());
        penyewaan.setTanggalRencanaKembali(request.getTanggalRencanaKembali());
        penyewaan.setTotalHarga(hitungTotal(mobilBaru, request.getTanggalSewa(), request.getTanggalRencanaKembali()));

        return toResponse(penyewaanRepository.save(penyewaan));
    }

    @Transactional
    public void delete(Long id) {
        Penyewaan penyewaan = getEntity(id);

        if (pengembalianRepository.existsByPenyewaanIdPenyewaan(id)) {
            throw new BusinessException("Penyewaan " + penyewaan.getNomorPenyewaan()
                    + " sudah memiliki data pengembalian sehingga tidak dapat dihapus");
        }

        // Pembatalan penyewaan: mobil kembali tersedia.
        penyewaan.getMobil().setStatus(StatusMobil.TERSEDIA);
        penyewaanRepository.delete(penyewaan);
    }

    public Penyewaan getEntity(Long id) {
        return penyewaanRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Penyewaan dengan id " + id + " tidak ditemukan"));
    }

    private PenyewaanResponse toResponse(Penyewaan penyewaan) {
        boolean sudahDikembalikan = pengembalianRepository
                .existsByPenyewaanIdPenyewaan(penyewaan.getIdPenyewaan());
        return PenyewaanResponse.from(penyewaan, sudahDikembalikan);
    }

    private void ensureMobilTersedia(Mobil mobil) {
        if (mobil.getStatus() != StatusMobil.TERSEDIA) {
            throw new BusinessException("Mobil " + mobil.getNamaMobil()
                    + " (" + mobil.getNomorPolisi() + ") tidak dapat disewakan karena statusnya "
                    + mobil.getStatus().getLabel());
        }
    }

    private void validateTanggal(LocalDate tanggalSewa, LocalDate tanggalRencanaKembali) {
        if (!tanggalRencanaKembali.isAfter(tanggalSewa)) {
            throw new BusinessException("Tanggal rencana kembali harus setelah tanggal sewa");
        }
    }

    private BigDecimal hitungTotal(Mobil mobil, LocalDate tanggalSewa, LocalDate tanggalRencanaKembali) {
        long jumlahHari = ChronoUnit.DAYS.between(tanggalSewa, tanggalRencanaKembali);
        return mobil.getHargaSewa()
                .multiply(BigDecimal.valueOf(jumlahHari))
                .setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Format nomor: SVY-20261217-0001
     * Urutan dihitung dari nomor terakhir hari ini, sehingga selalu naik.
     */
    private String generateNomor() {
        String prefix = "SVY-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + "-";
        int urut = penyewaanRepository.findTopByNomorPenyewaanStartingWithOrderByNomorPenyewaanDesc(prefix)
                .map(p -> Integer.parseInt(p.getNomorPenyewaan().substring(prefix.length())) + 1)
                .orElse(1);
        return prefix + String.format("%04d", urut);
    }
}
