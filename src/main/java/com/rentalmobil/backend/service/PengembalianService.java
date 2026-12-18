package com.rentalmobil.backend.service;

import com.rentalmobil.backend.dto.PengembalianRequest;
import com.rentalmobil.backend.dto.PengembalianResponse;
import com.rentalmobil.backend.entity.KondisiMobil;
import com.rentalmobil.backend.entity.Mobil;
import com.rentalmobil.backend.entity.Pengembalian;
import com.rentalmobil.backend.entity.Penyewaan;
import com.rentalmobil.backend.entity.StatusMobil;
import com.rentalmobil.backend.exception.BusinessException;
import com.rentalmobil.backend.exception.ResourceNotFoundException;
import com.rentalmobil.backend.repository.PengembalianRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Service transaksi Pengembalian.
 *
 * Aturan bisnis utama:
 * 1. Nomor pengembalian dibuat otomatis: PGB-yyyyMMdd-0001
 * 2. Satu penyewaan hanya boleh memiliki satu pengembalian
 * 3. Jika kondisi mobil BAIK -> status mobil TERSEDIA
 *    Jika kondisi RUSAK_RINGAN / RUSAK_BERAT -> status mobil PERAWATAN
 * 4. Menghapus pengembalian akan mengembalikan status mobil menjadi DISEWA
 */
@Service
@Transactional(readOnly = true)
public class PengembalianService {

    private final PengembalianRepository pengembalianRepository;
    private final PenyewaanService penyewaanService;

    public PengembalianService(PengembalianRepository pengembalianRepository,
                               PenyewaanService penyewaanService) {
        this.pengembalianRepository = pengembalianRepository;
        this.penyewaanService = penyewaanService;
    }

    public List<PengembalianResponse> findAll() {
        return pengembalianRepository.findAllByOrderByIdPengembalianDesc()
                .stream()
                .map(PengembalianResponse::from)
                .toList();
    }

    public PengembalianResponse findById(Long id) {
        return PengembalianResponse.from(getEntity(id));
    }

    @Transactional
    public PengembalianResponse create(PengembalianRequest request) {
        Penyewaan penyewaan = penyewaanService.getEntity(request.getPenyewaanId());

        if (pengembalianRepository.existsByPenyewaanIdPenyewaan(penyewaan.getIdPenyewaan())) {
            throw new BusinessException("Penyewaan " + penyewaan.getNomorPenyewaan()
                    + " sudah memiliki data pengembalian");
        }
        validateTanggal(request.getTanggalKembali(), penyewaan);

        Pengembalian pengembalian = new Pengembalian();
        pengembalian.setNomorPengembalian(generateNomor());
        pengembalian.setTanggalKembali(request.getTanggalKembali());
        pengembalian.setKondisiMobil(request.getKondisiMobil());
        pengembalian.setPenyewaan(penyewaan);

        perbaruiStatusMobil(penyewaan.getMobil(), request.getKondisiMobil());

        return PengembalianResponse.from(pengembalianRepository.save(pengembalian));
    }

    @Transactional
    public PengembalianResponse update(Long id, PengembalianRequest request) {
        Pengembalian pengembalian = getEntity(id);
        Penyewaan penyewaan = pengembalian.getPenyewaan();

        validateTanggal(request.getTanggalKembali(), penyewaan);

        pengembalian.setTanggalKembali(request.getTanggalKembali());
        pengembalian.setKondisiMobil(request.getKondisiMobil());

        perbaruiStatusMobil(penyewaan.getMobil(), request.getKondisiMobil());

        return PengembalianResponse.from(pengembalianRepository.save(pengembalian));
    }

    @Transactional
    public void delete(Long id) {
        Pengembalian pengembalian = getEntity(id);

        // Data pengembalian dibatalkan -> mobil dianggap masih disewa.
        pengembalian.getPenyewaan().getMobil().setStatus(StatusMobil.DISEWA);
        pengembalianRepository.delete(pengembalian);
    }

    public Pengembalian getEntity(Long id) {
        return pengembalianRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Pengembalian dengan id " + id + " tidak ditemukan"));
    }

    private void validateTanggal(LocalDate tanggalKembali, Penyewaan penyewaan) {
        if (tanggalKembali.isBefore(penyewaan.getTanggalSewa())) {
            throw new BusinessException("Tanggal kembali tidak boleh sebelum tanggal sewa ("
                    + penyewaan.getTanggalSewa() + ")");
        }
    }

    private void perbaruiStatusMobil(Mobil mobil, KondisiMobil kondisiMobil) {
        if (kondisiMobil.perluPerawatan()) {
            mobil.setStatus(StatusMobil.PERAWATAN);
        } else {
            mobil.setStatus(StatusMobil.TERSEDIA);
        }
    }

    /**
     * Format nomor: PGB-20261217-0001
     */
    private String generateNomor() {
        String prefix = "PGB-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + "-";
        int urut = pengembalianRepository.findTopByNomorPengembalianStartingWithOrderByNomorPengembalianDesc(prefix)
                .map(p -> Integer.parseInt(p.getNomorPengembalian().substring(prefix.length())) + 1)
                .orElse(1);
        return prefix + String.format("%04d", urut);
    }
}
