import json
import tempfile
import unittest
from pathlib import Path
from aggregate_samples import aggregate

def sample(i,split,bounds):
    return {"schema":"realscale:geomorph_sample/v1","profile_id":"u_valley",
      "source":{"sample_id":f"s{i}","source_sha256":f"{i:064x}","split":split,"surface_type":"DTM","crs":"EPSG:32611"},
      "spatial":{"native_bounds_m":bounds,"geographic_bounds_deg":[-120+i*.01,35,-119.99+i*.01,35.01],"detail_limit_m":1},
      "strict_sea_relative_height_eligibility":{"eligible":True},
      "stats":{"relief_p95_p05_m":100+i,"slope_deg":{"p50":10,"p95":30},"abs_laplacian_per_m":{"p95":.01},
        "residual_rms_m_by_smoothing_m":{"10":2.0,"30":4.0},
        "semivariograms":{"1":{"x_m2":1.0,"z_m2":.8},"2":{"x_m2":2.0,"z_m2":1.5}}}}

class AggregateSamplesTest(unittest.TestCase):
    def write(self,d,rows):
        paths=[]
        for i,row in enumerate(rows):
            p=Path(d)/f"{i}.json";p.write_text(json.dumps(row));paths.append(str(p))
        return paths
    def test_independent_train_holdout_and_joint_features(self):
        with tempfile.TemporaryDirectory() as d:
            rows=[sample(1,"train",[0,0,10,10]),sample(2,"train",[20,0,30,10]),sample(3,"train",[40,0,50,10]),
                  sample(4,"holdout",[60,0,70,10]),sample(5,"holdout",[80,0,90,10])]
            result=aggregate("u_valley",self.write(d,rows))
            self.assertEqual(result["schema"],"realscale:geomorph_evidence/v2")
            self.assertEqual(result["sample_counts"],{"train":3,"holdout":2})
            self.assertTrue(result["native_resolution_m"]["all_samples_1m_or_finer"])
            self.assertIn("roughness_rms_10m",result["features"])
            self.assertIn("semivariogram_log_anisotropy_lag_1",result["features"])
            self.assertEqual(len(result["train"][0]["vector"]),len(result["features"]))
    def test_float_roundoff_at_touching_geographic_edges_is_not_overlap(self):
        with tempfile.TemporaryDirectory() as d:
            rows=[sample(1,"train",[0,0,10,10]),sample(2,"train",[20,0,30,10]),sample(3,"train",[40,0,50,10]),
                  sample(4,"holdout",[60,0,70,10]),sample(5,"holdout",[80,0,90,10])]
            # The fixture creates adjacent geographic edges using decimal floats.
            # Their sub-nanodegree representation noise must not create a false overlap.
            result=aggregate("u_valley",self.write(d,rows))
            self.assertTrue(result["spatial_independence"]["checked"])

    def test_reject_overlapping_training_samples(self):
        with tempfile.TemporaryDirectory() as d:
            rows=[sample(1,"train",[0,0,10,10]),sample(2,"train",[5,5,15,15]),sample(3,"train",[40,0,50,10]),
                  sample(4,"holdout",[60,0,70,10]),sample(5,"holdout",[80,0,90,10])]
            with self.assertRaisesRegex(ValueError,"overlap"):aggregate("u_valley",self.write(d,rows))
    def test_reject_duplicate_hash(self):
        with tempfile.TemporaryDirectory() as d:
            rows=[sample(1,"train",[0,0,10,10]),sample(2,"train",[20,0,30,10]),sample(3,"train",[40,0,50,10]),
                  sample(4,"holdout",[60,0,70,10]),sample(5,"holdout",[80,0,90,10])]
            rows[1]["source"]["source_sha256"]=rows[0]["source"]["source_sha256"]
            with self.assertRaisesRegex(ValueError,"duplicate"):aggregate("u_valley",self.write(d,rows))

if __name__=="__main__":unittest.main()
