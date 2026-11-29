package com.portfolio.notify.service;

import com.portfolio.notify.api.NotificationResponse;
import java.util.List;

public interface NotificationQueryService {

    List<NotificationResponse> listMine();
}
