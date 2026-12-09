package com.livetv.iptvonline.smartiptv.Main.Activity;

import androidx.appcompat.app.AppCompatActivity;

import com.livetv.iptvonline.smartiptv.Main.adsmanege.QuizAdManege;

public class BaseActivity extends AppCompatActivity {

    @Override
    protected void onResume() {
        super.onResume();

        if (QuizAdManege.isQuizOpen) {

            QuizAdManege.isQuizOpen = false;


                if (QuizAdManege.pendingQuizCallback != null) {

                    QuizAdManege.pendingQuizCallback
                            .onCompeteAds(true);

                }

        }
    }
}
