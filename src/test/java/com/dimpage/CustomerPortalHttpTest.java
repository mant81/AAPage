package com.dimpage;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class CustomerPortalHttpTest extends HttpBoundaryTest {
 @SuppressWarnings("unchecked") @Test void actualHttpEnforcesProjectCustomerBoundariesAndMutationCsrf()throws Exception {
  var owner=member();var a=member();var b=member();var stranger=member();
  var payload=json.readValue(users.load(owner.id()).get("payload").toString(),Map.class);
  payload.put("projects",List.of(Map.of("id","A","name","프로젝트 A"),Map.of("id","B","name","프로젝트 B")));
  db.update("UPDATE dim_workspaces SET payload=? WHERE owner_id=?",json.writeValueAsString(payload),owner.id());
  var response=owner.browser().call("POST","/api/customer-portals",Map.of("projectId","A"),true);assertEquals(200,response.statusCode());String pa=json.readValue(response.body(),Map.class).get("id").toString();
  response=owner.browser().call("POST","/api/customer-portals",Map.of("projectId","B"),true);assertEquals(200,response.statusCode());String pb=json.readValue(response.body(),Map.class).get("id").toString();
  assertEquals(403,owner.browser().call("POST","/api/customer-portals/"+pa+"/members",Map.of("email",a.email()),false).statusCode());
  assertEquals(200,owner.browser().call("POST","/api/customer-portals/"+pa+"/members",Map.of("email",a.email()),true).statusCode());
  assertEquals(200,owner.browser().call("POST","/api/customer-portals/"+pb+"/members",Map.of("email",b.email()),true).statusCode());
  assertEquals(404,a.browser().call("GET","/api/customer-portals/"+pa+"/qas",null,true).statusCode());
  assertEquals(200,a.browser().call("POST","/api/customer-portals/"+pa+"/accept",Map.of(),true).statusCode());
  assertEquals(200,b.browser().call("POST","/api/customer-portals/"+pb+"/accept",Map.of(),true).statusCode());
  var content=Map.of("title","A private QA","details","A details","kind","BUG");
  assertEquals(403,a.browser().call("POST","/api/customer-portals/"+pa+"/qas",content,false).statusCode());
  response=a.browser().call("POST","/api/customer-portals/"+pa+"/qas",content,true);assertEquals(200,response.statusCode());String qa=json.readValue(response.body(),Map.class).get("id").toString();
  var stats=owner.browser().call("GET","/api/customer-portals/"+pa+"/stats",null,true);assertEquals(200,stats.statusCode());assertTrue(stats.body().contains(a.email()));assertFalse(stats.body().contains(b.email()));
  assertEquals(404,a.browser().call("GET","/api/customer-portals/"+pa+"/stats",null,true).statusCode());
  assertEquals(404,a.browser().call("GET","/api/customer-portals/"+pa+"/qas?requester="+b.id(),null,true).statusCode());
  assertEquals(404,a.browser().call("POST","/api/customer-portals/"+pa+"/members/bulk",Map.of("emails",List.of(b.email())),true).statusCode());
  assertEquals(200,owner.browser().call("POST","/api/customer-portals/"+pa+"/members/bulk",Map.of("emails",List.of("future-http@example.test")),true).statusCode());
  assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM dim_users WHERE email='future-http@example.test'",Integer.class));
  for(var rejected:List.of(b.browser(),stranger.browser())){
   assertEquals(404,rejected.call("GET","/api/customer-portals/"+pa,null,true).statusCode());
   assertEquals(404,rejected.call("GET","/api/customer-portals/"+pa+"/qas",null,true).statusCode());
   assertEquals(404,rejected.call("GET","/api/customer-portals/"+pa+"/qas/"+qa,null,true).statusCode());
   assertEquals(404,rejected.call("POST","/api/customer-portals/"+pa+"/qas",content,true).statusCode());
  }
  assertEquals(404,b.browser().call("GET","/api/customer-portals/"+pb+"/qas/"+qa,null,true).statusCode());
  assertEquals(404,a.browser().call("PATCH","/api/customer-portals/"+pa+"/qas/"+qa,Map.of("status","COMPLETED","revision",1),true).statusCode());
  response=owner.browser().call("PATCH","/api/customer-portals/"+pa+"/qas/"+qa,Map.of("status","IN_PROGRESS","revision",1),true);assertEquals(200,response.statusCode());
  assertEquals(409,owner.browser().call("PATCH","/api/customer-portals/"+pa+"/qas/"+qa,Map.of("status","COMPLETED","revision",1),true).statusCode());
  response=a.browser().call("GET","/api/customer-portals/"+pa+"/qas/"+qa,null,true);assertEquals(200,response.statusCode());assertTrue(response.headers().firstValue("cache-control").orElse("").contains("no-store"));
  assertEquals(401,new Browser().call("GET","/api/customer-portals/"+pa+"/qas",null,true).statusCode());
  var members=json.readValue(owner.browser().call("GET","/api/customer-portals/"+pa+"/members",null,true).body(),List.class);String grant=((Map<?,?>)members.getFirst()).get("id").toString();
  assertEquals(204,owner.browser().call("DELETE","/api/customer-portals/"+pa+"/members/"+grant,null,true).statusCode());
  assertEquals(404,a.browser().call("GET","/api/customer-portals/"+pa+"/qas/"+qa,null,true).statusCode());
 }
}
