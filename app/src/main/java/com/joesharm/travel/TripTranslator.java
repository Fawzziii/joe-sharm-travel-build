package com.joesharm.travel;

import com.google.android.gms.tasks.*;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.translate.*;
import java.util.*;

/** English input only. Never publishes a partially translated trip. */
final class TripTranslator {
    interface Progress { void update(String language); }
    static Task<Store.Trip> translate(Store.Trip trip, Progress progress) {
        Task<Store.Trip> chain=Tasks.forResult(trip);
        String[] targets={TranslateLanguage.RUSSIAN,TranslateLanguage.ITALIAN,TranslateLanguage.ARABIC};
        for(int i=0;i<targets.length;i++){
            final int index=i;final String target=targets[i];
            chain=chain.onSuccessTask(t->{
                progress.update(target);
                Translator translator=Translation.getClient(new TranslatorOptions.Builder()
                    .setSourceLanguage(TranslateLanguage.ENGLISH).setTargetLanguage(target).build());
                return translator.downloadModelIfNeeded(new DownloadConditions.Builder().build())
                    .onSuccessTask(v->{
                        Task<String> title=translator.translate(t.tEn);
                        Task<String> desc=translator.translate(t.dEn);
                        return Tasks.whenAllSuccess(title,desc).continueWith(task->{
                            if(!task.isSuccessful())throw task.getException();
                            String a=title.getResult(),b=desc.getResult();
                            if(a.trim().isEmpty()||b.trim().isEmpty())throw new IllegalStateException("Translation returned empty text.");
                            if(index==0){t.tRu=a;t.dRu=b;}
                            if(index==1){t.tIt=a;t.dIt=b;}
                            if(index==2){t.tAr=a;t.dAr=b;}
                            return t;
                        });
                    }).addOnCompleteListener(task->translator.close());
            });
        }
        return chain;
    }
    static Task<List<Store.Trip>> translateAll(List<Store.Trip> trips,Progress p){
        Task<List<Store.Trip>> chain=Tasks.forResult(new ArrayList<>());
        for(Store.Trip t:trips)chain=chain.onSuccessTask(out->translate(t,p).continueWith(task->{if(!task.isSuccessful())throw task.getException();out.add(task.getResult());return out;}));
        return chain;
    }
}

