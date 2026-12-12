/*
 * (C) Copyright 2026 Boni Garcia (https://bonigarcia.dev/)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

// Translator used by the desktop application of DualSub. It is built with
// bergamot-translator (the engine of Firefox Translations) and uses the
// models of Mozilla.
//
// Usage: dualsub-translator [--threads N] model1.yml [model2.yml]
//
// With two models, the text is translated with the first and then with the
// second (pivot through English). The program prints "ready" when the models
// are loaded. Then it reads batches of texts from the standard input, one text
// per line and an empty line at the end of each batch, and it writes the
// translations in the same way (one per line, then an empty line). It ends
// when the standard input is closed.

#include <future>
#include <iostream>
#include <string>
#include <thread>
#include <vector>

#include "translator/parser.h"
#include "translator/response.h"
#include "translator/response_options.h"
#include "translator/service.h"

namespace bt = marian::bergamot;

static std::string oneLine(std::string text) {
  for (char &c : text) {
    if (c == '\n' || c == '\r') c = ' ';
  }
  return text;
}

int main(int argc, char *argv[]) {
  std::ios::sync_with_stdio(false);
  size_t threads = std::max(1u, std::min(4u, std::thread::hardware_concurrency()));
  std::vector<std::string> configs;
  for (int i = 1; i < argc; i++) {
    std::string arg = argv[i];
    if (arg == "--threads" && i + 1 < argc) {
      threads = std::max(1, std::stoi(argv[++i]));
    } else if (arg == "--version") {
      std::cout << "dualsub-translator (bergamot-translator)" << std::endl;
      return 0;
    } else {
      configs.push_back(arg);
    }
  }
  if (configs.empty() || configs.size() > 2) {
    std::cerr << "Usage: dualsub-translator [--threads N] model1.yml [model2.yml]" << std::endl;
    return 2;
  }

  try {
    bt::AsyncService::Config config;
    config.numWorkers = threads;
    config.cacheSize = 0;
    config.logger.level = "warn";
    bt::AsyncService service(config);

    std::vector<std::shared_ptr<bt::TranslationModel>> models;
    for (auto &path : configs) {
      models.push_back(service.createCompatibleModel(bt::parseOptionsFromFilePath(path, /*validate=*/false)));
    }
    std::cout << "ready" << std::endl;

    bt::ResponseOptions options;
    options.alignment = false;
    options.qualityScores = false;
    options.HTML = false;

    std::vector<std::string> batch;
    std::string line;
    while (std::getline(std::cin, line)) {
      if (!line.empty() && line.back() == '\r') line.pop_back();
      if (!line.empty()) {
        batch.push_back(line);
        continue;
      }
      std::vector<std::future<bt::Response>> futures;
      for (auto &text : batch) {
        auto promise = std::make_shared<std::promise<bt::Response>>();
        futures.push_back(promise->get_future());
        auto callback = [promise](bt::Response &&response) { promise->set_value(std::move(response)); };
        if (models.size() == 1) {
          service.translate(models[0], std::move(text), callback, options);
        } else {
          service.pivot(models[0], models[1], std::move(text), callback, options);
        }
      }
      for (auto &future : futures) {
        std::cout << oneLine(future.get().target.text) << '\n';
      }
      std::cout << '\n' << std::flush;
      batch.clear();
    }
  } catch (const std::exception &e) {
    std::cerr << "error: " << e.what() << std::endl;
    return 1;
  }
  return 0;
}
