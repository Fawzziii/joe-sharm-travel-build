package com.joesharm.travel;

import android.content.Context;
import java.util.*;
import com.google.firebase.firestore.*;

/** Screen-facing adapter; local mode exists only for deterministic unit tests. */
final class TrialStore {
    private final Store local;
    final CloudStore cloud;
    private final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final android.content.SharedPreferences prefs;
    TrialStore(Context c,boolean testMode){
        local=testMode?new Store(c):null;
        cloud=testMode?null:new CloudStore(c,ClientConfig.API_KEY,ClientConfig.APP_ID);
        prefs=c.getSharedPreferences("jst_data",Context.MODE_PRIVATE);
    }
    /** The number typed at the desk, kept on this phone even when the booking cannot carry it. */
    void saveLocalPhone(String bookingId,String phone){Store.saveLocalPhone(prefs,bookingId,phone);}
    String localPhone(String bookingId){return Store.localPhone(prefs,bookingId);}
    /** Cash taken with no network: kept on the phone and sent when there is one. */
    List<Store.PendingPay> pendingPays(){return Store.pendingPays(prefs);}
    void addPendingPay(Store.PendingPay p){Store.addPendingPay(prefs,p);}
    void removePendingPay(String opId){Store.removePendingPay(prefs,opId);}
    boolean hasPendingPay(String bookingId){return Store.hasPendingPay(prefs,bookingId);}
    /** A cancellation with no network: kept on the phone and sent when there is one. */
    List<Store.PendingCancel> pendingCancels(){return Store.pendingCancels(prefs);}
    void addPendingCancel(Store.PendingCancel c){Store.addPendingCancel(prefs,c);}
    void removePendingCancel(String bookingId){Store.removePendingCancel(prefs,bookingId);}
    boolean hasPendingCancel(String bookingId){return Store.hasPendingCancel(prefs,bookingId);}
    Store.User guestOverride;
    void guest(){if(cloud!=null)cloud.startGuest();else{Store.User g=new Store.User();g.uid="";g.email="";g.name="";g.role="guest";guestOverride=g;}}
    Store.User session(){if(guestOverride!=null)return guestOverride;return cloud==null?local.session():cloud.session();}
    void logout(){guestOverride=null;if(cloud==null)local.logout();else cloud.logout();}
    Map<String,String> contacts(){return cloud==null?local.contacts():cloud.contacts();}
    void changePassword(String p,CloudStore.Done<Void> d){if(cloud==null){d.ok(null);}else cloud.changePassword(p,d);}
    void setContacts(Map<String,String> m,CloudStore.Done<Void> d){
        if(cloud==null){local.setContacts(m);d.ok(null);}else cloud.setContacts(m,d);
    }
    List<Store.Trip> trips(){return cloud==null?local.trips():cloud.trips();}
    Store.Trip trip(String id){return cloud==null?local.trip(id):cloud.trip(id);}
    List<Store.Departure> departures(String tripId){return cloud==null?local.departures(tripId):cloud.departures(tripId);}
    Store.Departure departure(String tripId,String start){return cloud==null?local.departure(tripId,start):cloud.departure(tripId,start);}
    int bookedSeats(String tripId,String start){
        if(cloud!=null)return cloud.bookedSeats(tripId,start);
        int n=0;
        for(Store.Booking b:local.bookings())if(b.tripId.equals(tripId)&&b.date.equals(start)&&!b.cancelled())n+=b.seats;
        return n;
    }
    boolean roleKnown(){return cloud==null||cloud.roleKnown();}
    String cachedRole(){return cloud==null?"":cloud.cachedRole();}
    void healDepartures(){if(cloud!=null)cloud.healDepartures();}
    void saveTrip(Store.Trip t,boolean isNew,CloudStore.Done<Void>d){
        if(cloud==null){if(isNew)local.addTrip(t);else local.updateTrip(t);d.ok(null);}
        else cloud.saveTrip(t,isNew,d);
    }
    List<Store.Booking> bookings(){return cloud==null?local.bookings():cloud.bookings();}
    List<Store.Review> reviews(String id,boolean hidden){return cloud==null?local.reviews(id,hidden):cloud.reviews(id,hidden);}
    List<Store.Review> reviewsAll(){
        if(cloud==null)return local.reviewsAll();
        List<Store.Review> out=new ArrayList<Store.Review>();
        for(Store.Trip t:cloud.trips())out.addAll(cloud.reviews(t.id,true));
        return out;
    }
    double avgRating(String id){return cloud==null?local.avgRating(id):cloud.ratingAvg(id);}
    int reviewCount(String id){return cloud==null?reviews(id,false).size():cloud.ratingCount(id);}
    // The admin card wants the average of every review: one aggregate, no documents.
    double globalRating(){return cloud==null?local.avgRating(""):cloud.globalRating();}
    int globalCount(){return cloud==null?0:cloud.globalCount();}
    void ensureGlobalRating(){if(cloud!=null)cloud.ensureGlobalRating();}
    void watchTripReviews(String id){if(cloud!=null)cloud.watchTripReviews(id);}
    void loadReviewsPage(String id, boolean top, com.google.firebase.firestore.DocumentSnapshot after, CloudStore.Done<CloudStore.RevPage> d){
        if(cloud!=null)cloud.loadReviewsPage(id, top, after, d);}
    boolean isEmpty(){return trips().isEmpty();}
    Store.User register(String n,String e,String p){if(local==null)throw new IllegalStateException("Use async registration");return local.register(n,e,p);}
    Store.User login(String e,String p){if(local==null)throw new IllegalStateException("Use async sign in");return local.login(e,p);}
    void resume(CloudStore.Done<Store.User>d){if(cloud==null)d.ok(local.session());else cloud.resume(d);}
    void login(String e,String p,CloudStore.Done<Store.User>d){if(cloud==null)d.ok(local.login(e,p));else cloud.login(e,p,d);}
    void register(String n,String e,String p,String ph,CloudStore.Done<Store.User>d){if(cloud==null)d.ok(local.register(n,e,p));else cloud.register(n,e,p,ph,d);}
    void updateTrip(Store.Trip t,CloudStore.Done<Void>d){if(cloud==null){local.updateTrip(t);d.ok(null);}else cloud.updateTrip(t,d);}
    void deleteTrip(String id,CloudStore.Done<Void>d){if(cloud==null){local.deleteTrip(id);d.ok(null);}else cloud.deleteTrip(id,d);}
    void addTrip(Store.Trip t,CloudStore.Done<Void>d){if(cloud==null){local.addTrip(t);d.ok(null);}else cloud.addTrip(t,d);}
    void book(String id,int n,int children,int language,String pickup,String date,CloudStore.Done<Store.Booking>d){
        if(cloud!=null){cloud.book(id,n,children,language,pickup,date,d);return;}
        String code=local.book(id,local.session(),n,language,pickup,date);
        if(code==null){d.fail(new IllegalStateException("Not enough seats"));return;}
        Store.Booking b=new Store.Booking();b.code=code;d.ok(b);
    }
    void bookWalkIn(String tripId,int seats,String date,String name,String phone,String pickup,int language,CloudStore.Done<Store.Booking>d){
        if(cloud!=null){cloud.bookWalkIn(tripId,seats,date,name,phone,pickup,language,d);return;}
        String code=local.book(tripId,local.session(),seats,language,pickup,date);
        if(code==null){d.fail(new IllegalStateException("Not enough seats"));return;}
        Store.Booking b=new Store.Booking();b.code=code;d.ok(b);
    }
    void collect(String id,long amount,long amountUsd,String by,String opId,long paidAt,CloudStore.Done<Void>d){
        if(cloud!=null){cloud.collect(id,amount,amountUsd,by,opId,paidAt,d);return;}
        Store.Booking b=null;
        for(Store.Booking x:local.bookings())if(x.id.equals(id))b=x;
        if(b==null){d.fail(new IllegalStateException("Booking not found."));return;}
        if(b.hasOp(opId)){d.ok(null);return;}
        long due=b.usdLedger()?b.dueUsd():b.due();
        long wantUsd=amountUsd>0?amountUsd:amount;
        if(due<=0){d.fail(new IllegalStateException("This booking is already paid in full."));return;}
        if(wantUsd<=0){d.fail(new IllegalStateException("Enter the amount you received."));return;}
        if(wantUsd>due){d.fail(new IllegalStateException("That is more than the remaining amount."));return;}
        Store.Payment p=new Store.Payment();p.amount=amount;p.amountUsd=amountUsd>0?amountUsd:amount;p.ts=System.currentTimeMillis();p.by=by;p.opId=opId==null?"":opId;
        b.payments.add(p);local.saveBooking(b);d.ok(null);
    }
    com.google.firebase.firestore.ListenerRegistration watchAdmins(CloudStore.Done<java.util.Set<String>>d){
        if(cloud==null){d.ok(new java.util.HashSet<String>());return null;}
        return cloud.watchAdmins(d);
    }
    void saveBooking(Store.Booking b){if(local!=null)local.saveBooking(b);}
    void cancel(String id,CloudStore.Done<Void>d){if(cloud==null){if(local.cancel(id))d.ok(null);else d.fail(new IllegalStateException("Cannot cancel"));}else cloud.cancel(id,d);}
    void adminCancel(String id,String reason,CloudStore.Done<Void>d){ adminCancel(id,d); }
    /** The desk's refund decision travels with the cancel; -1 means it was never made. */
    void adminCancel(String id,String reason,long refund,CloudStore.Done<Void>d){if(cloud==null){if(local.cancel(id))d.ok(null);else d.fail(new IllegalStateException("Cannot cancel"));}else cloud.adminCancel(id,reason,refund,d);}
    /** 198: the desk's cancel with its optional note, forwarded as it stands. */
    void adminCancel(String id,String reasonKey,String reason,long refund,String note,CloudStore.Done<Void>d){if(cloud==null){if(local.cancel(id))d.ok(null);else d.fail(new IllegalStateException("Cannot cancel"));}else cloud.adminCancel(id,reasonKey,reason,refund,note,d);}
    /** The desk's cancel with the reason key it picked: the key is what the booking keeps. */
    void adminCancel(String id,String reasonKey,String reason,long refund,CloudStore.Done<Void>d){if(cloud==null){if(local.cancel(id))d.ok(null);else d.fail(new IllegalStateException("Cannot cancel"));}else cloud.adminCancel(id,reasonKey,reason,refund,d);}
    void adminCancel(String id,CloudStore.Done<Void>d){if(cloud==null){if(local.cancel(id))d.ok(null);else d.fail(new IllegalStateException("Cannot cancel"));}else cloud.adminCancel(id,d);}
    void addReview(String bookingId,String id,int rating,String text,List<String>photos,CloudStore.Done<Void>d){if(cloud==null){local.addReview(id,local.session(),rating,text,photos);d.ok(null);}else cloud.addReview(bookingId,id,rating,text,photos,d);}
    void addReview(String id,int rating,String text,List<String>photos,CloudStore.Done<Void>d){if(cloud==null){local.addReview(id,local.session(),rating,text,photos);d.ok(null);}else cloud.addReview(id,rating,text,photos,d);}
    void setReviewHidden(String id,boolean hidden,CloudStore.Done<Void>d){if(cloud==null){local.setReviewHidden(id,hidden);d.ok(null);}else cloud.hide(id,hidden,d);}
    List<Store.User> users(){return local==null?Collections.singletonList(session()):local.users();}
    void deleteAccount(CloudStore.Done<Void> d){
        if(cloud!=null){cloud.deleteAccount(d);return;}
        Store.User u=local.session();
        if(u==null){d.fail(new IllegalStateException("Sign in first."));return;}
        local.deleteAccount(u.email);
        d.ok(null);
    }
    void setRole(String email,String role){if(local!=null)local.setRole(email,role);}
}
