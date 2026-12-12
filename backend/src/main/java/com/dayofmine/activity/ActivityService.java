package com.dayofmine.activity;
import org.springframework.stereotype.Service;
@Service public class ActivityService{private final ActivityRepository repo;public ActivityService(ActivityRepository r){repo=r;}public void add(Long u,String type,String entity,Long id,String summary){var a=new ActivityLog();a.userId=u;a.type=type;a.entityType=entity;a.entityId=id;a.summary=summary;repo.save(a);}}

