package com.rentalmobil.backend.config;

import com.rentalmobil.backend.dto.PengembalianRequest;
import com.rentalmobil.backend.dto.PenyewaanRequest;
import com.rentalmobil.backend.dto.PenyewaanResponse;
import com.rentalmobil.backend.entity.Karyawan;
import com.rentalmobil.backend.entity.KondisiMobil;
import com.rentalmobil.backend.entity.Mobil;
import com.rentalmobil.backend.entity.Pelanggan;
import com.rentalmobil.backend.entity.StatusMobil;
import com.rentalmobil.backend.repository.KaryawanRepository;
import com.rentalmobil.backend.repository.MobilRepository;
import com.rentalmobil.backend.repository.PelangganRepository;
import com.rentalmobil.backend.service.PengembalianService;
import com.rentalmobil.backend.service.PenyewaanService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Mengisi data contoh (seed) saat aplikasi pertama kali dijalankan,
 * supaya dashboard dan halaman data langsung terisi untuk demo UAS.
 *
 * Data hanya dibuat jika tabel Mobil masih kosong.
 */
@Component
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final MobilRepository mobilRepository;
    private final PelangganRepository pelangganRepository;
    private final KaryawanRepository karyawanRepository;
    private final PenyewaanService penyewaanService;
    private final PengembalianService pengembalianService;

    public DataInitializer(MobilRepository mobilRepository,
                           PelangganRepository pelangganRepository,
                           KaryawanRepository karyawanRepository,
                           PenyewaanService penyewaanService,
                           PengembalianService pengembalianService) {
        this.mobilRepository = mobilRepository;
        this.pelangganRepository = pelangganRepository;
        this.karyawanRepository = karyawanRepository;
        this.penyewaanService = penyewaanService;
        this.pengembalianService = pengembalianService;
    }

    @Override
    public void run(String... args) {
        if (mobilRepository.count() > 0) {
            return;
        }

        Mobil avanza = mobilRepository.save(new Mobil("Toyota Avanza", "B 1234 XYZ", "Toyota", 2022, new BigDecimal("350000"), StatusMobil.TERSEDIA));
        mobilRepository.save(new Mobil("Honda Brio", "B 5678 ABC", "Honda", 2021, new BigDecimal("300000"), StatusMobil.TERSEDIA));
        mobilRepository.save(new Mobil("Mitsubishi Xpander", "B 9012 DEF", "Mitsubishi", 2023, new BigDecimal("450000"), StatusMobil.TERSEDIA));
        mobilRepository.save(new Mobil("Toyota Innova", "B 3456 GHI", "Toyota", 2020, new BigDecimal("500000"), StatusMobil.TERSEDIA));
        mobilRepository.save(new Mobil("Daihatsu Terios", "B 7890 JKL", "Daihatsu", 2019, new BigDecimal("325000"), StatusMobil.PERAWATAN));
        Mobil hrv = mobilRepository.save(new Mobil("Honda HR-V", "B 2345 MNO", "Honda", 2022, new BigDecimal("400000"), StatusMobil.TERSEDIA));

        Pelanggan budi = pelangganRepository.save(new Pelanggan("Budi Santoso", "Jl. Merdeka No. 10, Jakarta", "081234567890"));
        Pelanggan siti = pelangganRepository.save(new Pelanggan("Siti Aminah", "Jl. Asia Afrika No. 25, Bandung", "082345678901"));
        pelangganRepository.save(new Pelanggan("Andi Wijaya", "Jl. Pemuda No. 7, Surabaya", "083456789012"));
        pelangganRepository.save(new Pelanggan("Dewi Lestari", "Jl. Malioboro No. 3, Yogyakarta", "085678901234"));

        Karyawan rudi = karyawanRepository.save(new Karyawan("Rudi Hartono", "Manajer Operasional", "081111222333"));
        Karyawan maya = karyawanRepository.save(new Karyawan("Maya Sari", "Staf Administrasi", "082222333444"));
        karyawanRepository.save(new Karyawan("Fajar Nugroho", "Staf Pemasaran", "083333444555"));

        // Transaksi aktif (mobil menjadi DISEWA).
        PenyewaanRequest sewaAktif = new PenyewaanRequest();
        sewaAktif.setMobilId(hrv.getIdMobil());
        sewaAktif.setPelangganId(budi.getIdPelanggan());
        sewaAktif.setKaryawanId(maya.getIdKaryawan());
        sewaAktif.setTanggalSewa(LocalDate.now().minusDays(2));
        sewaAktif.setTanggalRencanaKembali(LocalDate.now().plusDays(3));
        penyewaanService.create(sewaAktif);

        // Transaksi selesai (mobil kembali TERSEDIA setelah pengembalian).
        PenyewaanRequest sewaSelesai = new PenyewaanRequest();
        sewaSelesai.setMobilId(avanza.getIdMobil());
        sewaSelesai.setPelangganId(siti.getIdPelanggan());
        sewaSelesai.setKaryawanId(rudi.getIdKaryawan());
        sewaSelesai.setTanggalSewa(LocalDate.now().minusDays(10));
        sewaSelesai.setTanggalRencanaKembali(LocalDate.now().minusDays(5));
        PenyewaanResponse selesai = penyewaanService.create(sewaSelesai);

        PengembalianRequest kembali = new PengembalianRequest();
        kembali.setPenyewaanId(selesai.getIdPenyewaan());
        kembali.setTanggalKembali(LocalDate.now().minusDays(6));
        kembali.setKondisiMobil(KondisiMobil.BAIK);
        pengembalianService.create(kembali);

        log.info("Data awal (seed) berhasil dibuat: 6 mobil, 4 pelanggan, 3 karyawan, 2 penyewaan, 1 pengembalian.");
    }
}
