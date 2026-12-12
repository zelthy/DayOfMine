package com.dayofmine.homepage;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;
public interface HomepageAssetRepository extends JpaRepository<HomepageAsset,String> {
 Optional<HomepageAsset> findByIdAndUserId(String id,Long userId);
 @Query("select coalesce(sum(a.size),0) from HomepageAsset a where a.userId=:userId")
 long usedBytes(Long userId);
}
