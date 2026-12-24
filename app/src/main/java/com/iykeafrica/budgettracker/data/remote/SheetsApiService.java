package com.iykeafrica.budgettracker.data.remote;

import java.util.Map;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.POST;
import retrofit2.http.Url;

public interface SheetsApiService {
    @POST
    Call<FetchResponse> call(@Url String url, @Body Map<String, Object> body);
}
