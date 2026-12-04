import json
import tempfile
import unittest
from pathlib import Path
import numpy as np
import rasterio
from rasterio.transform import from_origin
from measure_dem import statistics, measure, sha256_file

class MetricDemTest(unittest.TestCase):
    def test_slope_in_meters(self):
        h=np.tile(np.arange(64,dtype=float)*2,(64,1))
        s=statistics(h,2,2)
        self.assertAlmostEqual(s["slope_deg"]["p50"],45)
        self.assertAlmostEqual(s["laplacian_per_m"]["p50"],0)
        self.assertGreaterEqual(s["abs_laplacian_per_m"]["p95"],0)
        self.assertEqual(s["native_spacing_m"],[2,2])
        self.assertNotIn("100",s["residual_rms_m_by_smoothing_m"])

    def test_reject_invalid_data(self):
        with self.assertRaises(ValueError):
            statistics(np.ones((32,32))*np.nan,1,1)
        with self.assertRaises(ValueError):
            statistics(np.ones((32,32)),0,1)

    def test_projected_raster_and_provenance(self):
        with tempfile.TemporaryDirectory() as directory:
            f=Path(directory)/"sample.tif"
            h=np.tile(np.arange(32,dtype=np.float32),(32,1))
            with rasterio.open(f,"w",driver="GTiff",height=32,width=32,count=1,dtype="float32",crs="EPSG:32611",transform=from_origin(500000,4000000,1,1)) as dst:
                dst.write(h,1)
            meta={"dataset":"synthetic test fixture","source_url":"test fixture","license_url":"test fixture","vertical_datum":"test sea datum","sample_id":"fixture","source_sha256":sha256_file(f),"split":"holdout","surface_type":"DTM","elevation_unit":"meter","sea_relative_confirmed":True,"vertical_datum_normalized_to_msl":True,"vertical_datum_offset_m":0,"vertical_datum_conversion_source":"documented synthetic MSL fixture"}
            r=measure("u_valley",f,meta)
            self.assertEqual(r["strict_sea_relative_height_eligibility"],{"eligible":True,"min_y":63,"max_y":94,"vertical_datum_offset_m":0,"conversion_source":"documented synthetic MSL fixture"})
            self.assertEqual(r["status"],"measured_statistics_not_runtime_fit")
            self.assertEqual(r["spatial"]["native_bounds_m"],[500000.0,3999968.0,500032.0,4000000.0])
            self.assertEqual(r["spatial"]["area_m2"],1024.0)
            self.assertEqual(r["spatial"]["detail_limit_m"],1.0)
            self.assertTrue(r["native_resolution_eligibility"]["one_meter_or_finer"])
            meta["sea_relative_confirmed"]=False
            self.assertFalse(measure("u_valley",f,meta)["strict_sea_relative_height_eligibility"]["eligible"])
            meta["sea_relative_confirmed"]=True
            meta["vertical_datum_conversion_source"]=""
            self.assertFalse(measure("u_valley",f,meta)["strict_sea_relative_height_eligibility"]["eligible"])
            meta["vertical_datum_conversion_source"]="documented synthetic MSL fixture"
            meta["source_sha256"]="wrong"
            with self.assertRaises(ValueError):
                measure("u_valley",f,meta)

if __name__=="__main__":
    unittest.main()
