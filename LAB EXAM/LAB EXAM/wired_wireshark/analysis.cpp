
#include <iostream>
#include <fstream>
#include <string>
#include <vector>
#include <map>
#include <iomanip>
using namespace std;

struct Packet {
    string number, time, source, destination;
    string protocol, length, info;
};

// Split CSV line into individual fields
vector<string> splitCSV(const string& line) {
    vector<string> values;
    string value;
    bool quoted = false;

    for (size_t i = 0; i < line.size(); i++) {

        if (line[i] == '"') {
            if (quoted && i + 1 < line.size() &&
                line[i + 1] == '"') {
                value += '"';
                i++;
            } else {
                quoted = !quoted;
            }
        }

        else if (line[i] == ',' && !quoted) {
            values.push_back(value);
            value.clear();
        }

        else {
            value += line[i];
        }
    }

    values.push_back(value);
    return values;
}

// Get CSV field using column name
string getField(const vector<string>& row,
                const map<string, int>& columns,
                const string& name) {

    auto it = columns.find(name);

    if (it == columns.end() ||
        it->second >= (int)row.size())
        return "";

    return row[it->second];
}

// Traffic analysis
void analysis(const vector<Packet>& packets) {

    map<string, int> counts;
    long long totalBytes = 0;

    for (const Packet& p : packets) {
        counts[p.protocol]++;
        totalBytes += stoll(p.length);
    }

    cout << "\n========== ANALYSIS ==========\n";
    cout << "Total Packets: " << packets.size() << endl;

    cout << fixed << setprecision(2);

    cout << "\n----- PROTOCOL DISTRIBUTION -----\n";

    for (const auto& entry : counts) {

        double percentage =
            100.0 * entry.second / packets.size();

        cout << entry.first << " : "
             << entry.second << " packets ("
             << percentage << "%)\n";
    }

    cout << "\n----- PACKET SIZE -----\n";

    cout << "Total Captured Bytes: "
         << totalBytes << endl;

    if (!packets.empty()) {
        cout << "Average Packet Size: "
             << (double)totalBytes / packets.size()
             << " bytes\n";
    }
}

int main(int argc, char* argv[]) {

    string filename = argc > 1
        ? argv[1] : "cn_wireshark analysis.csv";

    ifstream file(filename);

    if (!file) {
        cout << "Cannot open file: " << filename << endl;
        return 1;
    }

    string line;
    getline(file, line);

    if (!line.empty() && line.back() == '\r')
        line.pop_back();

    // Remove UTF-8 BOM if present
    if (line.size() >= 3 &&
        (unsigned char)line[0] == 0xEF &&
        (unsigned char)line[1] == 0xBB &&
        (unsigned char)line[2] == 0xBF)
        line.erase(0, 3);

    vector<string> header = splitCSV(line);
    map<string, int> columns;

    for (int i = 0; i < (int)header.size(); i++)
        columns[header[i]] = i;

    vector<Packet> packets;

    // Read packets from CSV
    while (getline(file, line)) {

        if (!line.empty() && line.back() == '\r')
            line.pop_back();

        if (line.empty())
            continue;

        vector<string> row = splitCSV(line);

        Packet p;

        p.number = getField(row, columns, "No.");
        p.time = getField(row, columns, "Time");
        p.source = getField(row, columns, "Source");
        p.destination = getField(row, columns, "Destination");
        p.protocol = getField(row, columns, "Protocol");
        p.length = getField(row, columns, "Length");
        p.info = getField(row, columns, "Info");

        if (!p.number.empty())
            packets.push_back(p);
    }

    file.close();

    analysis(packets);

    return 0;
}
