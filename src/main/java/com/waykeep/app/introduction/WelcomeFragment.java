package com.waykeep.app.introduction;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;

import com.waykeep.app.databinding.WelcomeBinding;

/** First-run page one: what Waykeep is and the three facts that define it. */
public class WelcomeFragment extends Fragment {

    public static WelcomeFragment newInstance() {
        return new WelcomeFragment();
    }

    private WelcomeBinding viewBinding;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        viewBinding = WelcomeBinding.inflate(inflater, container, false);
        return viewBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewBinding.welcomeContinue.setOnClickListener(v -> {
            if (getActivity() instanceof IntroductionActivity activity) {
                activity.advance();
            }
        });
        viewBinding.welcomeSkip.setOnClickListener(v -> {
            if (getActivity() instanceof IntroductionActivity activity) {
                activity.finishIntroduction();
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        viewBinding = null;
    }
}
